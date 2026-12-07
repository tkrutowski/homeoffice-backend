package net.focik.homeoffice.devices.infrastructure.claude;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.devices.domain.exception.DeviceExtractionException;
import net.focik.homeoffice.devices.domain.exception.DeviceNotValidException;
import net.focik.homeoffice.devices.domain.parse.DeviceExtractorPort;
import net.focik.homeoffice.devices.domain.parse.DeviceSourceDocument;
import net.focik.homeoffice.devices.domain.parse.ParsedDevice;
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
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Odczyt danych urządzenia (faktura, zrzut sklepu, tabliczka znamionowa, tekst) przez Claude.
 * Wzorzec jak w {@code LoanScheduleClaudeExtractorAdapter}: surowy HttpClient i wymuszony json_schema.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DeviceClaudeExtractorAdapter implements DeviceExtractorPort {

    private static final String ANTHROPIC_API_URL = "https://api.anthropic.com/v1/messages";
    /** Odmowa modelu jest ponawiana po stronie API na modelu zastępczym wybranym przez Anthropic. */
    private static final String FALLBACK_BETA = "server-side-fallback-2026-07-01";
    private static final int TIMEOUT_SECONDS = 180;
    private static final int MAX_TOKENS = 16000;
    private static final int MAX_ATTEMPTS = 3;
    private static final List<Integer> RETRYABLE_STATUS_CODES = List.of(429, 500, 502, 503, 529);
    private static final long RETRY_BACKOFF_MILLIS = 1500;
    private static final int MAX_TEXT_CHARS = 100_000;

    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp");
    private static final List<String> FIELDS = List.of("name", "deviceType", "firm", "purchaseDate",
            "purchaseAmount", "warrantyEndDate", "warrantyMonths", "insuranceEndDate");
    private static final Set<String> DATE_FIELDS = Set.of("purchaseDate", "warrantyEndDate", "insuranceEndDate");

    @Value("${spring.ai.anthropic.api-key:}")
    private String apiKey;

    @Value("${devices.parse.model:claude-opus-5-5}")
    private String model;

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build();

    private static final String SYSTEM_PROMPT = """
            Odczytujesz dane o jednym urządzeniu (sprzęt elektroniczny, AGD, podzespół komputera) z załączników:
            faktur, paragonów, zrzutów stron sklepów, zdjęć tabliczek znamionowych i pudełek albo wklejonego tekstu.
            Wynik użytkownik przejrzy przed zapisaniem w domowej ewidencji sprzętu. Podawaj tylko to, co widać
            w załącznikach - nie uzupełniaj parametrów ani dat z własnej wiedzy o modelu.

            Pola (fields) - tylko te, które udało się odczytać:
            - name: krótka nazwa z marką i modelem, bez dopisków marketingowych.
            - deviceType: rodzaj urządzenia. Użyj nazwy z podanej listy, jeśli któraś pasuje, inaczej zaproponuj
              krótką polską nazwę.
            - firm: sprzedawca (sklep), nie producent i nie nabywca.
            - purchaseDate: data zakupu (YYYY-MM-DD) - z faktury lub paragonu.
            - purchaseAmount: cena brutto tego urządzenia, liczba z kropką dziesiętną, bez waluty.
            - warrantyEndDate: koniec gwarancji (YYYY-MM-DD), tylko gdy załącznik podaje datę.
            - warrantyMonths: długość gwarancji w miesiącach, gdy podany jest okres zamiast daty.
            - insuranceEndDate: koniec ubezpieczenia (YYYY-MM-DD).
            - source: nazwa załącznika, z którego pochodzi wartość („tekst” dla wklejonego tekstu).

            Parametry (params): dane techniczne i numer seryjny, z polskimi nazwami i wartościami z jednostkami.
            Gdy podano nazwy parametrów, które urządzenie już ma, dla tej samej cechy użyj dokładnie tej nazwy.

            notes: krótkie uwagi po polsku o tym, co użytkownik powinien sprawdzić (np. nieczytelny numer, kilka
            pozycji na fakturze - napisz, którą wzięto). Nie przepisuj danych nabywcy.

            Jeśli w załącznikach nie ma informacji o żadnym urządzeniu, ustaw isDevice na false i zwróć puste listy.
            """;

    @Override
    public ParsedDevice extract(List<DeviceSourceDocument> documents, List<String> deviceTypes,
                                List<String> paramNames) {
        if (apiKey == null || apiKey.isEmpty()) {
            log.warn("spring.ai.anthropic.api-key not set, cannot read device data");
            throw new DeviceExtractionException("Odczyt przez AI jest niedostępny (brak klucza Claude API).");
        }

        List<Map<String, Object>> content = new ArrayList<>();
        for (DeviceSourceDocument document : documents) {
            content.addAll(toContentBlocks(document));
        }
        content.add(textBlock("Rodzaje w bazie: " + String.join(", ", deviceTypes)
                + (paramNames.isEmpty() ? "" : "\nNazwy parametrów urządzenia: " + String.join(", ", paramNames))
                + "\nOdczytaj dane urządzenia z powyższych załączników."));

        return parseResponse(send(buildRequestBody(content)));
    }

    private List<Map<String, Object>> toContentBlocks(DeviceSourceDocument document) {
        String name = document.fileName() != null ? document.fileName() : "tekst";
        String type = document.mediaType() == null ? "" : document.mediaType().toLowerCase(Locale.ROOT);
        if ("image/jpg".equals(type)) type = "image/jpeg";

        if ("application/pdf".equals(type) || IMAGE_TYPES.contains(type)) {
            String blockType = IMAGE_TYPES.contains(type) ? "image" : "document";
            Map<String, Object> source = Map.of("type", "base64", "media_type", type,
                    "data", Base64.getEncoder().encodeToString(document.data()));
            // Nazwa przed plikiem, żeby model mógł ją podać w „source”.
            return List.of(textBlock("Załącznik „" + name + "”:"), Map.of("type", blockType, "source", source));
        }
        if (type.startsWith("text/")) {
            String text = new String(document.data(), StandardCharsets.UTF_8);
            if (text.length() > MAX_TEXT_CHARS)
                throw new DeviceNotValidException("Tekst jest za długi (ponad " + MAX_TEXT_CHARS + " znaków).");
            return List.of(textBlock("Załącznik „" + name + "”:\n" + text));
        }
        throw new DeviceNotValidException("Nieobsługiwany plik „" + name
                + "”. Dodaj zdjęcie (JPG, PNG, WEBP), PDF albo wklej tekst.");
    }

    private static Map<String, Object> textBlock(String text) {
        return Map.of("type", "text", "text", text);
    }

    private String buildRequestBody(List<Map<String, Object>> content) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("max_tokens", MAX_TOKENS);
        body.put("system", SYSTEM_PROMPT);
        body.put("messages", List.of(Map.of("role", "user", "content", content)));
        body.put("output_config", Map.of(
                "effort", "medium",
                "format", Map.of("type", "json_schema", "schema", responseSchema())));
        body.put("fallbacks", "default");
        return objectMapper.writeValueAsString(body);
    }

    private static Map<String, Object> responseSchema() {
        Map<String, Object> string = Map.of("type", "string");
        Map<String, Object> field = object(Map.of(
                "field", Map.of("type", "string", "enum", FIELDS), "value", string, "source", string));
        Map<String, Object> param = object(Map.of("name", string, "value", string, "source", string));
        return object(Map.of(
                "isDevice", Map.of("type", "boolean"),
                "fields", Map.of("type", "array", "items", field),
                "params", Map.of("type", "array", "items", param),
                "notes", Map.of("type", "array", "items", string)));
    }

    private static Map<String, Object> object(Map<String, Object> properties) {
        return Map.of("type", "object", "properties", properties,
                "required", List.copyOf(properties.keySet()), "additionalProperties", false);
    }

    private String send(String requestBody) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(ANTHROPIC_API_URL))
                .header("Content-Type", "application/json")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .header("anthropic-beta", FALLBACK_BETA)
                .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            String reason;
            try {
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200)
                    return response.body();
                if (!RETRYABLE_STATUS_CODES.contains(response.statusCode())) {
                    log.error("Claude API returned status {} for device: {}", response.statusCode(), response.body());
                    throw new DeviceExtractionException(
                            "Odczyt się nie udał (błąd Claude API " + response.statusCode() + ").");
                }
                reason = "status " + response.statusCode();
            } catch (IOException e) {
                reason = "network error/timeout: " + e.getMessage();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new DeviceExtractionException("Przerwano odczyt.", e);
            }
            log.warn("Claude API call for device failed (attempt {}/{}): {}", attempt, MAX_ATTEMPTS, reason);
            if (attempt < MAX_ATTEMPTS)
                sleep(RETRY_BACKOFF_MILLIS * attempt);
        }
        throw new DeviceExtractionException("Odczyt się nie udał - spróbuj ponownie za chwilę.");
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DeviceExtractionException("Przerwano odczyt.", e);
        }
    }

    ParsedDevice parseResponse(String responseBody) {
        JsonNode root = objectMapper.readTree(responseBody);
        String stopReason = root.path("stop_reason").asString("");
        if ("refusal".equals(stopReason))
            throw new DeviceExtractionException("Model odmówił odczytu tych załączników.");
        if ("max_tokens".equals(stopReason))
            throw new DeviceNotValidException("Za dużo danych do odczytu naraz - dodaj mniej załączników.");

        // Odpowiedź zawiera też bloki thinking - JSON jest w ostatnim bloku text.
        String text = null;
        for (JsonNode block : root.path("content")) {
            if ("text".equals(block.path("type").asString("")))
                text = block.path("text").asString();
        }
        if (text == null)
            throw new DeviceExtractionException("Nieoczekiwana odpowiedź modelu.");

        JsonNode json = objectMapper.readTree(text);
        Map<String, ParsedDevice.Field> fields = new LinkedHashMap<>();
        for (JsonNode node : json.path("fields")) {
            String name = node.path("field").asString("");
            String value = normalize(name, node.path("value").asString(""));
            if (FIELDS.contains(name) && value != null)
                fields.putIfAbsent(name, new ParsedDevice.Field(name, value, node.path("source").asString("")));
        }
        List<ParsedDevice.Param> params = new ArrayList<>();
        for (JsonNode node : json.path("params")) {
            String name = node.path("name").asString("").trim();
            String value = node.path("value").asString("").trim();
            if (!name.isEmpty() && !value.isEmpty())
                params.add(new ParsedDevice.Param(name, value, node.path("source").asString("")));
        }
        List<String> notes = new ArrayList<>();
        json.path("notes").forEach(note -> notes.add(note.asString()));

        return new ParsedDevice(json.path("isDevice").asBoolean(false), List.copyOf(fields.values()), params, notes);
    }

    /** Daty i liczby w jednym formacie; nieczytelna wartość = null (pole pomijane). */
    static String normalize(String field, String raw) {
        String value = raw.trim();
        if (value.isEmpty())
            return null;
        if (DATE_FIELDS.contains(field)) {
            try {
                return LocalDate.parse(value).toString();
            } catch (DateTimeParseException e) {
                return null;
            }
        }
        if ("purchaseAmount".equals(field) || "warrantyMonths".equals(field)) {
            String cleaned = value.replaceAll("(?i)zł|pln", "").replaceAll("[\\s\\u00a0]", "");
            cleaned = cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')
                    ? cleaned.replace(".", "").replace(',', '.')
                    : cleaned.replace(",", "");
            try {
                BigDecimal number = new BigDecimal(cleaned);
                return number.signum() > 0 ? number.toPlainString() : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return value;
    }
}
