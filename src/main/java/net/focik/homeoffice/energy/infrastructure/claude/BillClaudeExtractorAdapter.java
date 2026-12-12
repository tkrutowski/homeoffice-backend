package net.focik.homeoffice.energy.infrastructure.claude;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.energy.domain.exception.BillExtractionException;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.domain.port.secondary.BillExtractorPort;
import org.javamoney.moneta.Money;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.*;

/**
 * Odczyt rachunku za prąd (PDF albo zdjęcie) przez Claude. Wzorzec HTTP jak {@code LoanScheduleClaudeExtractorAdapter}:
 * surowy HttpClient, wymuszony json_schema, {@code fallbacks: default}. Model tylko przepisuje tabele - kontrolę
 * (ilość × cena, odczyty, sumy, ceny vs cennik) robi {@code BillValidator}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BillClaudeExtractorAdapter implements BillExtractorPort {

    private static final String ANTHROPIC_API_URL = "https://api.anthropic.com/v1/messages";
    private static final String FALLBACK_BETA = "server-side-fallback-2026-07-01";
    private static final int TIMEOUT_SECONDS = 300;
    private static final int MAX_TOKENS = 16000;
    private static final int MAX_ATTEMPTS = 3;
    private static final List<Integer> RETRYABLE_STATUS_CODES = List.of(429, 500, 502, 503, 529);
    private static final long[] RETRY_BACKOFF_MILLIS = {1000, 3000};
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp");
    private static final String PLN = "PLN";

    @Value("${spring.ai.anthropic.api-key:}")
    private String apiKey;

    @Value("${energy.bill.model:claude-opus-5-5}")
    private String model;

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build();

    static final String SYSTEM_PROMPT = """
            Przepisujesz rachunek (fakturę rozliczeniową) za energię elektryczną polskiego sprzedawcy/operatora
            (np. Enea, PGE, Tauron, Energa, E.ON) do JSON. Liczy się wierne przepisanie liczb - nie poprawiaj,
            nie przeliczaj i nie uzupełniaj wartości, których nie ma w dokumencie.

            Liczby zwracaj jako tekst z kropką dziesiętną, bez spacji, separatorów tysięcy i waluty.
            UWAGA na format polskich rachunków:
            - ceny i kwoty mają przecinek dziesiętny: "0,5030" -> "0.5030", "108,65" -> "108.65";
            - WSKAZANIA LICZNIKA mają zwykle kropkę jako separator tysięcy: "12.521" -> "12521" (nie 12.521!).
              Sprawdź: wskazanie bieżące − poprzednie (× mnożna) musi dać ilość z kolumny „Ilość” (np. 12521 − 12305 = 216).
            Daty w formacie YYYY-MM-DD (na rachunku DD.MM.RRRR).

            Pola:
            - number (numer faktury), periodFrom / periodTo („Za okres od … do …”), tariffName („Grupa taryfowa”, np. G11),
              ppe („Kod PPE”), consumptionKwh (łączne zużycie, np. „Zużycie: 672 kWh”), netTotal („Ogółem wartość” netto),
              vatTotal i grossTotal (jeśli dokument je podaje, inaczej null), exciseAmount („naliczono akcyzę w kwocie …”),
              annualKwh („Energia zużyta w roku …”), priorPeriodKwh („w analogicznym okresie poprzedniego roku”).
            - readings: każdy wiersz tabeli „Odczyty”: meterNumber (numer licznika), zone, date, current („Wskazanie bieżące”),
              previous („Wskazanie poprzednie”), multiplier („Mnożna”), quantity („Ilość”), losses („Straty”, brak = "0"),
              method („Sposób odczytu”, np. „Zdalny”).
            - lines: każdy wiersz z należnością z części „Sprzedaż energii” (category SALE) i „Usługa dystrybucji” (DISTRIBUTION).
              name = nazwa opłaty z nagłówka grupy (np. „Energia elektryczna czynna”, „Opłata stała sieciowa - układ 3-fazowy”,
              „Opłata mocowa > 2800 kWh”, „Opłata zmienna sieciowa”, „Opłata jakościowa”, „Opłata OZE”, „Opłata kogeneracyjna”,
              „Opłata abonamentowa”) - bez strefy. zone: „całodobowa” -> ALL, „dzienna”/„szczytowa” -> DAY,
              „nocna”/„pozaszczytowa” -> NIGHT; brak strefy -> ALL. date = data podokresu z kolumny „Data” (null, jeśli brak).
              unit: kWh -> PER_KWH, zł/mc -> PER_MONTH. quantity = „Ilość” dla kWh albo „Ilość m-cy” dla opłat miesięcznych.
              unitPriceNet = „Cena jedn. netto”, netAmount = „Należność netto”, vatRate = „Stawka VAT” w procentach.
              Pomiń wiersze, w których ilość i należność są równe 0 (np. podokres bez opłaty), oraz wiersze podsumowań.
            - notes: krótkie uwagi po polsku tylko o problemach z odczytem (nieczytelna albo ucięta wartość). Bez uwag - pusta lista.
            - Jeśli dokument nie jest rachunkiem za energię elektryczną, ustaw isBill na false, a listy zostaw puste.
            """;

    private static final String USER_PROMPT = "Przepisz ten rachunek za prąd.";

    @Override
    public ParsedBill extract(BillDocument document) {
        if (apiKey == null || apiKey.isEmpty()) {
            log.warn("spring.ai.anthropic.api-key not set, cannot read energy bill");
            throw new BillExtractionException("Odczyt rachunku jest niedostępny (brak klucza Claude API).");
        }
        String requestBody = buildRequestBody(List.of(toContentBlock(document), Map.of("type", "text", "text", USER_PROMPT)));
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return callOnce(requestBody);
            } catch (IOException | RetryableApiException e) {
                log.warn("Energy bill extraction attempt {}/{} failed: {}", attempt, MAX_ATTEMPTS, e.getMessage());
                if (attempt == MAX_ATTEMPTS) {
                    throw new BillExtractionException("Odczyt rachunku się nie udał - spróbuj ponownie za chwilę.", e);
                }
                sleep(RETRY_BACKOFF_MILLIS[Math.min(attempt - 1, RETRY_BACKOFF_MILLIS.length - 1)]);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BillExtractionException("Przerwano odczyt rachunku.", e);
            }
        }
        throw new BillExtractionException("Odczyt rachunku się nie udał - spróbuj ponownie za chwilę.");
    }

    private static Map<String, Object> toContentBlock(BillDocument document) {
        String mediaType = mediaType(document);
        String data = Base64.getEncoder().encodeToString(document.data());
        if ("application/pdf".equals(mediaType)) {
            return Map.of("type", "document", "source", Map.of("type", "base64", "media_type", mediaType, "data", data));
        }
        if (IMAGE_TYPES.contains(mediaType)) {
            return Map.of("type", "image", "source", Map.of("type", "base64", "media_type", mediaType, "data", data));
        }
        throw new EnergyNotValidException("Nieobsługiwany plik „" + Objects.requireNonNullElse(document.fileName(), "?")
                + "”. Wgraj rachunek jako PDF albo zdjęcie (JPG, PNG, WEBP).");
    }

    /** Typ z nagłówka pliku, a gdy przeglądarka go nie podała - z rozszerzenia. */
    static String mediaType(BillDocument document) {
        String type = document.mediaType() == null ? "" : document.mediaType().toLowerCase(Locale.ROOT).trim();
        int semicolon = type.indexOf(';');
        if (semicolon >= 0) {
            type = type.substring(0, semicolon).trim();
        }
        if (!type.isEmpty() && !"application/octet-stream".equals(type)) {
            return "image/jpg".equals(type) ? "image/jpeg" : type;
        }
        String name = document.fileName() == null ? "" : document.fileName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".pdf")) return "application/pdf";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        if (name.endsWith(".webp")) return "image/webp";
        if (name.endsWith(".gif")) return "image/gif";
        return type;
    }

    private String buildRequestBody(List<Map<String, Object>> content) {
        Map<String, Object> outputConfig = new LinkedHashMap<>();
        outputConfig.put("effort", "medium");
        outputConfig.put("format", Map.of("type", "json_schema", "schema", responseSchema()));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("max_tokens", MAX_TOKENS);
        body.put("system", SYSTEM_PROMPT);
        body.put("messages", List.of(Map.of("role", "user", "content", content)));
        body.put("output_config", outputConfig);
        body.put("fallbacks", "default");
        return objectMapper.writeValueAsString(body);
    }

    private static Map<String, Object> object(Map<String, Object> properties) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.copyOf(properties.keySet()));
        schema.put("additionalProperties", false);
        return schema;
    }

    static Map<String, Object> responseSchema() {
        Map<String, Object> string = Map.of("type", "string");
        Map<String, Object> nullable = Map.of("type", List.of("string", "null"));
        Map<String, Object> zone = Map.of("type", "string", "enum", List.of("ALL", "DAY", "NIGHT"));

        Map<String, Object> reading = new LinkedHashMap<>();
        reading.put("meterNumber", nullable);
        reading.put("zone", zone);
        reading.put("date", string);
        reading.put("current", string);
        reading.put("previous", string);
        reading.put("multiplier", string);
        reading.put("quantity", string);
        reading.put("losses", string);
        reading.put("method", nullable);

        Map<String, Object> line = new LinkedHashMap<>();
        line.put("category", Map.of("type", "string", "enum", List.of("SALE", "DISTRIBUTION")));
        line.put("name", string);
        line.put("zone", zone);
        line.put("date", nullable);
        line.put("unit", Map.of("type", "string", "enum", List.of("PER_KWH", "PER_MONTH")));
        line.put("quantity", string);
        line.put("unitPriceNet", string);
        line.put("netAmount", string);
        line.put("vatRate", string);

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("isBill", Map.of("type", "boolean"));
        properties.put("number", nullable);
        properties.put("periodFrom", nullable);
        properties.put("periodTo", nullable);
        properties.put("tariffName", nullable);
        properties.put("ppe", nullable);
        properties.put("consumptionKwh", nullable);
        properties.put("netTotal", nullable);
        properties.put("vatTotal", nullable);
        properties.put("grossTotal", nullable);
        properties.put("exciseAmount", nullable);
        properties.put("annualKwh", nullable);
        properties.put("priorPeriodKwh", nullable);
        properties.put("readings", Map.of("type", "array", "items", object(reading)));
        properties.put("lines", Map.of("type", "array", "items", object(line)));
        properties.put("notes", Map.of("type", "array", "items", string));
        return object(properties);
    }

    private ParsedBill callOnce(String requestBody) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(ANTHROPIC_API_URL))
                .header("Content-Type", "application/json")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .header("anthropic-beta", FALLBACK_BETA)
                .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (RETRYABLE_STATUS_CODES.contains(response.statusCode())) {
            throw new RetryableApiException("Claude API returned status " + response.statusCode());
        }
        if (response.statusCode() != 200) {
            log.error("Claude API returned status {} for energy bill: {}", response.statusCode(), response.body());
            throw new BillExtractionException("Odczyt rachunku się nie udał (błąd Claude API " + response.statusCode() + ").");
        }
        return parseResponse(response.body());
    }

    ParsedBill parseResponse(String responseBody) {
        JsonNode root = objectMapper.readTree(responseBody);
        String stopReason = root.path("stop_reason").asString("");
        if ("refusal".equals(stopReason)) {
            log.warn("Claude refused to read the energy bill: {}", root.path("stop_details"));
            throw new BillExtractionException("Model odmówił odczytu tego rachunku.");
        }
        if ("max_tokens".equals(stopReason)) {
            throw new EnergyNotValidException("Rachunek jest za długi do odczytu naraz.");
        }
        String text = null;
        for (JsonNode block : root.path("content")) {
            if ("text".equals(block.path("type").asString(""))) {
                text = block.path("text").asString();
            }
        }
        if (text == null) {
            throw new BillExtractionException("Nieoczekiwana odpowiedź modelu przy odczycie rachunku.");
        }
        return toParsedBill(objectMapper.readTree(text));
    }

    static ParsedBill toParsedBill(JsonNode json) {
        if (!json.path("isBill").asBoolean(false)) {
            throw new EnergyNotValidException("To nie wygląda na rachunek za energię elektryczną.");
        }
        List<BillReading> readings = new ArrayList<>();
        for (JsonNode r : json.path("readings")) {
            readings.add(BillReading.builder()
                    .meterNumber(text(r.get("meterNumber")))
                    .zone(TariffZone.valueOf(r.path("zone").asString("ALL")))
                    .readingDate(date(r.get("date")))
                    .currentKwh(number(r.get("current")))
                    .previousKwh(number(r.get("previous")))
                    .multiplier(number(r.get("multiplier")))
                    .quantityKwh(number(r.get("quantity")))
                    .lossesKwh(number(r.get("losses")))
                    .method(text(r.get("method")))
                    .build());
        }
        List<BillLine> lines = new ArrayList<>();
        for (JsonNode l : json.path("lines")) {
            lines.add(BillLine.builder()
                    .category(EnergyCategory.valueOf(l.path("category").asString()))
                    .name(text(l.get("name")))
                    .zone(TariffZone.valueOf(l.path("zone").asString("ALL")))
                    .lineDate(date(l.get("date")))
                    .unit(BillingUnit.valueOf(l.path("unit").asString()))
                    .quantity(number(l.get("quantity")))
                    .unitPriceNet(money(l.get("unitPriceNet")))
                    .netAmount(money(l.get("netAmount")))
                    .vatRate(number(l.get("vatRate")))
                    .build());
        }
        Bill bill = Bill.builder()
                .number(text(json.get("number")))
                .periodFrom(date(json.get("periodFrom")))
                .periodTo(date(json.get("periodTo")))
                .tariffName(text(json.get("tariffName")))
                .ppe(text(json.get("ppe")))
                .consumptionKwh(number(json.get("consumptionKwh")))
                .netTotal(money(json.get("netTotal")))
                .vatTotal(money(json.get("vatTotal")))
                .grossTotal(money(json.get("grossTotal")))
                .exciseAmount(money(json.get("exciseAmount")))
                .annualKwh(number(json.get("annualKwh")))
                .priorPeriodKwh(number(json.get("priorPeriodKwh")))
                .readings(readings)
                .lines(lines)
                .build();
        List<String> notes = new ArrayList<>();
        json.path("notes").forEach(n -> notes.add(n.asString()));
        return new ParsedBill(bill, notes);
    }

    private static String text(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        String value = node.asString().trim();
        return value.isEmpty() ? null : value;
    }

    private static BigDecimal number(JsonNode node) {
        String value = text(node);
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value.replace(" ", "").replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new EnergyNotValidException("Nie udało się odczytać liczby z rachunku: " + value);
        }
    }

    private static Money money(JsonNode node) {
        BigDecimal value = number(node);
        return value == null ? null : Money.of(value, PLN);
    }

    private static LocalDate date(JsonNode node) {
        String value = text(node);
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (RuntimeException e) {
            throw new EnergyNotValidException("Nie udało się odczytać daty z rachunku: " + value);
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static final class RetryableApiException extends RuntimeException {
        RetryableApiException(String message) {
            super(message);
        }
    }
}
