package net.focik.homeoffice.finance.infrastructure.claude;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.finance.domain.exception.LoanNotValidException;
import net.focik.homeoffice.finance.domain.exception.LoanScheduleExtractionException;
import net.focik.homeoffice.finance.domain.loan.schedule.ExtractedScheduleRow;
import net.focik.homeoffice.finance.domain.loan.schedule.LoanScheduleExtraction;
import net.focik.homeoffice.finance.domain.loan.schedule.LoanScheduleExtractorPort;
import net.focik.homeoffice.finance.domain.loan.schedule.ScheduleDocument;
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
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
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
 * Odczyt harmonogramu rat z banku przez Claude. PDF i zdjęcia idą do modelu wprost (blok document / image),
 * arkusze XLSX/XLS są zamieniane na tekst ({@link SpreadsheetText}), CSV i wklejony tekst - jako tekst.
 * Wzorzec HTTP jak {@link LoanClaudeExtractorAdapter} (surowy HttpClient, wymuszony json_schema), ale osobny
 * model: przepisanie kilkudziesięciu wierszy liczb ze zrzutu ekranu wymaga dokładności, więc domyślnie
 * Claude Opus 5.5 zamiast Haiku z {@code spring.ai.anthropic.chat.options.model}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoanScheduleClaudeExtractorAdapter implements LoanScheduleExtractorPort {

    private static final String ANTHROPIC_API_URL = "https://api.anthropic.com/v1/messages";
    /** Odmowa modelu jest ponawiana po stronie API na modelu zastępczym wybranym przez Anthropic. */
    private static final String FALLBACK_BETA = "server-side-fallback-2026-07-01";
    private static final int TIMEOUT_SECONDS = 300;
    /** ~360 wierszy (kredyt na 30 lat) po ~50 tokenów + rozumowanie; więcej wymagałoby streamingu. */
    private static final int MAX_TOKENS = 21000;
    private static final int MAX_ATTEMPTS = 3;
    private static final List<Integer> RETRYABLE_STATUS_CODES = List.of(429, 500, 502, 503, 529);
    private static final long[] RETRY_BACKOFF_MILLIS = {1000, 3000};
    private static final int MAX_TEXT_CHARS = 200_000;

    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp");
    private static final Set<String> SPREADSHEET_TYPES = Set.of(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-excel");

    @Value("${spring.ai.anthropic.api-key:}")
    private String apiKey;

    @Value("${finance.loan-schedule.model:claude-opus-5-5}")
    private String model;

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build();

    private static final String SYSTEM_PROMPT = """
            Przepisujesz harmonogram spłaty kredytu z dokumentów banku (PDF, zrzuty ekranu, arkusze, tekst
            skopiowany ze strony banku) do JSON. Liczy się wierne przepisanie liczb - nie poprawiaj, nie przeliczaj
            i nie uzupełniaj wartości, których nie ma w dokumencie.

            Zasady:
            - Kilka załączników to zwykle kolejne fragmenty jednej tabeli (np. kilka zrzutów ekranu) - zwróć
              wszystkie raty ze wszystkich załączników w kolejności terminów. Zrzuty mogą na siebie nachodzić.
            - Każdy wiersz raty: date (termin płatności, YYYY-MM-DD; polskie daty mają format DD.MM.RRRR albo
              DD-MM-RRRR), amount (cała rata: „Rata”, „Rata spłaty”, „Wysokość raty”, „Kwota do zapłaty”),
              principal („Rata kapitałowa”, „Część kapitałowa”, „Kapitał”), interest („Rata odsetkowa”,
              „Część odsetkowa”, „Odsetki”), balance („Saldo”, „Zadłużenie”, „Kapitał pozostały do spłaty”)
              dokładnie tak, jak w dokumencie - nie zmieniaj go, nawet jeśli wygląda na saldo sprzed raty.
              Brak kolumny = null.
            - Kwoty: liczby z kropką dziesiętną, bez spacji, separatorów tysięcy i waluty (np. "21105.57").
            - Pomiń nagłówki, podsumowania („Suma”, „Razem”) i wiersz wypłaty kredytu (np. wiersz „0” z ratą 0) -
              datę wypłaty wpisz do disbursementDate.
            - loanAmount, interestRate (oprocentowanie nominalne w procentach, np. "9.5"), interestRateType
              ("FIXED" dla stałego, "VARIABLE" dla zmiennego), rrso (w procentach), disbursementDate - tylko jeśli
              dokument je podaje, inaczej null.
            - notes: krótkie uwagi po polsku tylko o problemach z samym odczytem (nieczytelna albo ucięta
              komórka czy wiersz). Nie zgłaszaj brakujących rat, luk między zrzutami ani niezgodności kwot - to
              sprawdzamy osobno. Bez uwag - pusta lista.
            - Jeśli w załącznikach nie ma harmonogramu rat kredytu, ustaw isSchedule na false i installments na
              pustą listę.
            """;

    private static final String USER_PROMPT = "Przepisz harmonogram rat z powyższych załączników.";

    @Override
    public LoanScheduleExtraction extract(List<ScheduleDocument> documents) {
        if (apiKey == null || apiKey.isEmpty()) {
            log.warn("spring.ai.anthropic.api-key not set, cannot read loan schedule");
            throw new LoanScheduleExtractionException("Odczyt harmonogramu jest niedostępny (brak klucza Claude API).");
        }

        List<Map<String, Object>> content = new ArrayList<>();
        for (ScheduleDocument document : documents) {
            content.add(toContentBlock(document));
        }
        content.add(Map.of("type", "text", "text", USER_PROMPT));

        String requestBody = buildRequestBody(content);
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return callOnce(requestBody);
            } catch (IOException e) {
                logAndMaybeRethrow(attempt, "network error/timeout: " + e.getMessage(), e);
            } catch (RetryableApiException e) {
                logAndMaybeRethrow(attempt, e.getMessage(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new LoanScheduleExtractionException("Przerwano odczyt harmonogramu.", e);
            }
            sleepBeforeRetry(attempt);
        }
        throw new LoanScheduleExtractionException("Odczyt harmonogramu się nie udał - spróbuj ponownie za chwilę.");
    }

    // ---------------------------------------------------------------- treść zapytania

    private Map<String, Object> toContentBlock(ScheduleDocument document) {
        String mediaType = mediaType(document);
        String name = document.fileName() != null ? document.fileName() : "tekst";
        if ("application/pdf".equals(mediaType)) {
            return Map.of("type", "document", "source", base64Source(mediaType, document.data()));
        }
        if (IMAGE_TYPES.contains(mediaType)) {
            return Map.of("type", "image", "source", base64Source(mediaType, document.data()));
        }
        String text;
        if (SPREADSHEET_TYPES.contains(mediaType)) {
            text = SpreadsheetText.toText(document.data(), name);
        } else if (mediaType.startsWith("text/")) {
            text = decodeText(document.data());
        } else {
            throw new LoanNotValidException("Nieobsługiwany plik „" + name
                    + "”. Wgraj PDF, zdjęcie (JPG, PNG, WEBP), arkusz XLSX / XLS albo CSV, albo wklej tekst harmonogramu.");
        }
        if (text.isBlank())
            throw new LoanNotValidException("Plik „" + name + "” jest pusty.");
        if (text.length() > MAX_TEXT_CHARS)
            throw new LoanNotValidException("Plik „" + name + "” jest za duży do odczytu (ponad "
                    + MAX_TEXT_CHARS + " znaków).");
        return Map.of("type", "text", "text", "Załącznik „" + name + "”:\n" + text);
    }

    /** Typ z nagłówka pliku, a gdy przeglądarka go nie podała (albo podała ogólny) - z rozszerzenia. */
    private static String mediaType(ScheduleDocument document) {
        String type = document.mediaType() == null ? "" : document.mediaType().toLowerCase(Locale.ROOT).trim();
        int semicolon = type.indexOf(';');
        if (semicolon >= 0)
            type = type.substring(0, semicolon).trim();
        if (!type.isEmpty() && !"application/octet-stream".equals(type))
            return "image/jpg".equals(type) ? "image/jpeg" : type;

        String name = document.fileName() == null ? "" : document.fileName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".pdf")) return "application/pdf";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        if (name.endsWith(".webp")) return "image/webp";
        if (name.endsWith(".gif")) return "image/gif";
        if (name.endsWith(".xlsx")) return SPREADSHEET_TYPES.stream().filter(t -> t.contains("openxml")).findFirst().orElseThrow();
        if (name.endsWith(".xls")) return "application/vnd.ms-excel";
        if (name.endsWith(".csv")) return "text/csv";
        if (name.endsWith(".txt")) return "text/plain";
        return type;
    }

    private static Map<String, Object> base64Source(String mediaType, byte[] data) {
        return Map.of("type", "base64", "media_type", mediaType, "data", Base64.getEncoder().encodeToString(data));
    }

    /** UTF-8, a gdy plik nim nie jest - Windows-1250 (eksporty CSV polskich banków). */
    private static String decodeText(byte[] data) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data))
                    .toString();
        } catch (CharacterCodingException e) {
            return new String(data, Charset.forName("windows-1250"));
        }
    }

    private String buildRequestBody(List<Map<String, Object>> content) {
        Map<String, Object> outputConfig = new LinkedHashMap<>();
        outputConfig.put("effort", "medium");
        outputConfig.put("format", Map.of("type", "json_schema", "schema", buildResponseSchema()));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("max_tokens", MAX_TOKENS);
        body.put("system", SYSTEM_PROMPT);
        body.put("messages", List.of(Map.of("role", "user", "content", content)));
        body.put("output_config", outputConfig);
        body.put("fallbacks", "default");
        return objectMapper.writeValueAsString(body);
    }

    private static Map<String, Object> buildResponseSchema() {
        Map<String, Object> nullableString = Map.of("type", List.of("string", "null"));

        Map<String, Object> rowProperties = new LinkedHashMap<>();
        rowProperties.put("date", Map.of("type", "string"));
        rowProperties.put("amount", Map.of("type", "string"));
        rowProperties.put("principal", nullableString);
        rowProperties.put("interest", nullableString);
        rowProperties.put("balance", nullableString);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("type", "object");
        row.put("properties", rowProperties);
        row.put("required", List.copyOf(rowProperties.keySet()));
        row.put("additionalProperties", false);

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("isSchedule", Map.of("type", "boolean"));
        properties.put("installments", Map.of("type", "array", "items", row));
        properties.put("loanAmount", nullableString);
        properties.put("interestRate", nullableString);
        properties.put("interestRateType", nullableString);
        properties.put("rrso", nullableString);
        properties.put("disbursementDate", nullableString);
        properties.put("notes", Map.of("type", "array", "items", Map.of("type", "string")));

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.copyOf(properties.keySet()));
        schema.put("additionalProperties", false);
        return schema;
    }

    // ---------------------------------------------------------------- wywołanie i odpowiedź

    private LoanScheduleExtraction callOnce(String requestBody) throws IOException, InterruptedException {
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

        if (RETRYABLE_STATUS_CODES.contains(response.statusCode()))
            throw new RetryableApiException("Claude API returned status " + response.statusCode() + ": " + response.body());
        if (response.statusCode() != 200) {
            log.error("Claude API returned status {} for loan schedule: {}", response.statusCode(), response.body());
            throw new LoanScheduleExtractionException("Odczyt harmonogramu się nie udał (błąd Claude API "
                    + response.statusCode() + ").");
        }
        return parseResponse(response.body());
    }

    LoanScheduleExtraction parseResponse(String responseBody) {
        JsonNode root = objectMapper.readTree(responseBody);
        String stopReason = root.path("stop_reason").asString("");
        if ("refusal".equals(stopReason)) {
            log.warn("Claude refused to read the loan schedule: {}", root.path("stop_details"));
            throw new LoanScheduleExtractionException("Model odmówił odczytu tego harmonogramu.");
        }
        if ("max_tokens".equals(stopReason))
            throw new LoanNotValidException("Harmonogram jest za długi do odczytu naraz - wgraj go w częściach.");

        // Odpowiedź zawiera też bloki thinking (i ewentualnie fallback) - JSON jest w ostatnim bloku text.
        String text = null;
        for (JsonNode block : root.path("content")) {
            if ("text".equals(block.path("type").asString("")))
                text = block.path("text").asString();
        }
        if (text == null)
            throw new LoanScheduleExtractionException("Nieoczekiwana odpowiedź modelu przy odczycie harmonogramu.");

        JsonNode json = objectMapper.readTree(text);
        List<ExtractedScheduleRow> rows = new ArrayList<>();
        for (JsonNode row : json.path("installments")) {
            rows.add(new ExtractedScheduleRow(
                    date(row, "date"),
                    amount(row, "amount"),
                    amount(row, "principal"),
                    amount(row, "interest"),
                    amount(row, "balance")));
        }
        List<String> notes = new ArrayList<>();
        json.path("notes").forEach(note -> notes.add(note.asString()));

        return new LoanScheduleExtraction(
                json.path("isSchedule").asBoolean(false),
                rows,
                amount(json, "loanAmount"),
                amount(json, "interestRate"),
                textOrNull(json, "interestRateType"),
                amount(json, "rrso"),
                date(json, "disbursementDate"),
                notes);
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asString();
    }

    /** Kwota z modelu - na wszelki wypadek toleruje spacje, przecinek dziesiętny i „zł”. Nieczytelna = null. */
    static BigDecimal parseAmount(String value) {
        if (value == null)
            return null;
        String cleaned = value.replaceAll("(?i)zł|pln|%", "").replaceAll("[\\s\\u00a0]", "");
        int comma = cleaned.lastIndexOf(',');
        int dot = cleaned.lastIndexOf('.');
        if (comma > dot) // "1.234,56" albo "1234,56" - przecinek dziesiętny
            cleaned = cleaned.replace(".", "").replace(',', '.');
        else // "1,234.56" - przecinek to separator tysięcy
            cleaned = cleaned.replace(",", "");
        if (cleaned.isEmpty())
            return null;
        try {
            return new BigDecimal(cleaned);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static BigDecimal amount(JsonNode node, String field) {
        return parseAmount(textOrNull(node, field));
    }

    private static LocalDate date(JsonNode node, String field) {
        String value = textOrNull(node, field);
        if (value == null || value.isBlank())
            return null;
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- ponawianie

    private void logAndMaybeRethrow(int attempt, String reason, Exception cause) {
        if (attempt >= MAX_ATTEMPTS) {
            log.error("Claude API call for loan schedule failed after {} attempts: {}", MAX_ATTEMPTS, reason);
            throw new LoanScheduleExtractionException("Odczyt harmonogramu się nie udał - spróbuj ponownie za chwilę.", cause);
        }
        log.warn("Claude API call for loan schedule failed (attempt {}/{}), retrying: {}", attempt, MAX_ATTEMPTS, reason);
    }

    private void sleepBeforeRetry(int attempt) {
        try {
            Thread.sleep(RETRY_BACKOFF_MILLIS[Math.min(attempt - 1, RETRY_BACKOFF_MILLIS.length - 1)]);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LoanScheduleExtractionException("Przerwano odczyt harmonogramu.", e);
        }
    }

    /** Błąd HTTP (429/5xx), który warto ponowić. */
    private static class RetryableApiException extends RuntimeException {
        RetryableApiException(String message) {
            super(message);
        }
    }
}
