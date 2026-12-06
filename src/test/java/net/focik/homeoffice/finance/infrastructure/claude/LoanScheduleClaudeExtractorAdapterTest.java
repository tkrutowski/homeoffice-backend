package net.focik.homeoffice.finance.infrastructure.claude;

import net.focik.homeoffice.finance.domain.exception.LoanNotValidException;
import net.focik.homeoffice.finance.domain.exception.LoanScheduleExtractionException;
import net.focik.homeoffice.finance.domain.loan.schedule.LoanScheduleExtraction;
import net.focik.homeoffice.finance.domain.loan.schedule.ScheduleDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoanScheduleClaudeExtractorAdapterTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private final LoanScheduleClaudeExtractorAdapter adapter = new LoanScheduleClaudeExtractorAdapter(objectMapper);

    private String response(String stopReason, String json) {
        return objectMapper.writeValueAsString(Map.of(
                "stop_reason", stopReason,
                "content", List.of(
                        Map.of("type", "thinking", "thinking", ""),
                        Map.of("type", "text", "text", json))));
    }

    @Test
    @DisplayName("parseResponse reads the JSON from the text block after a thinking block")
    void parseResponse_ShouldReadRowsAfterThinkingBlock() {
        String json = """
                {"isSchedule": true,
                 "installments": [
                   {"date": "2026-12-15", "amount": "964.28", "principal": "599.72", "interest": "364.56", "balance": "27678.45"},
                   {"date": "2027-01-15", "amount": "964,28", "principal": null, "interest": null, "balance": "27 039,52 zł"}
                 ],
                 "loanAmount": "28278.17", "interestRate": "14.5", "interestRateType": "FIXED", "rrso": null,
                 "disbursementDate": null, "notes": []}
                """;

        LoanScheduleExtraction extraction = adapter.parseResponse(response("end_turn", json));

        assertThat(extraction.isSchedule()).isTrue();
        assertThat(extraction.rows()).hasSize(2);
        assertThat(extraction.rows().get(0).date()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(extraction.rows().get(0).principal()).isEqualByComparingTo("599.72");
        assertThat(extraction.rows().get(1).amount()).isEqualByComparingTo("964.28");
        assertThat(extraction.rows().get(1).principal()).isNull();
        assertThat(extraction.rows().get(1).balance()).isEqualByComparingTo("27039.52");
        assertThat(extraction.interestRate()).isEqualByComparingTo("14.5");
        assertThat(extraction.interestRateType()).isEqualTo("FIXED");
    }

    @Test
    @DisplayName("refusal and max_tokens become readable errors")
    void parseResponse_ShouldMapStopReasons() {
        assertThatThrownBy(() -> adapter.parseResponse(response("refusal", "{}")))
                .isInstanceOf(LoanScheduleExtractionException.class);
        assertThatThrownBy(() -> adapter.parseResponse(response("max_tokens", "{")))
                .isInstanceOf(LoanNotValidException.class);
    }

    @Test
    @DisplayName("parseAmount handles Polish and English number formats")
    void parseAmount_ShouldHandleFormats() {
        assertThat(LoanScheduleClaudeExtractorAdapter.parseAmount("1 234,56")).isEqualByComparingTo("1234.56");
        assertThat(LoanScheduleClaudeExtractorAdapter.parseAmount("1.234,56 zł")).isEqualByComparingTo("1234.56");
        assertThat(LoanScheduleClaudeExtractorAdapter.parseAmount("1,234.56")).isEqualByComparingTo("1234.56");
        assertThat(LoanScheduleClaudeExtractorAdapter.parseAmount("9.5%")).isEqualByComparingTo("9.5");
        assertThat(LoanScheduleClaudeExtractorAdapter.parseAmount("-")).isNull();
    }

    @Test
    @DisplayName("unsupported files are rejected before calling the API")
    void extract_ShouldRejectUnsupportedFile() {
        ReflectionTestUtils.setField(adapter, "apiKey", "test-key");

        assertThatThrownBy(() -> adapter.extract(List.of(new ScheduleDocument("umowa.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", new byte[]{1}))))
                .isInstanceOf(LoanNotValidException.class)
                .hasMessageContaining("umowa.docx");
    }
}
