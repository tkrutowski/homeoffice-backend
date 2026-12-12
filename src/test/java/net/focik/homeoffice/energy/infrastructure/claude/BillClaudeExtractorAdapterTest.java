package net.focik.homeoffice.energy.infrastructure.claude;

import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("BillClaudeExtractorAdapter - odpowiedź modelu na rachunek")
class BillClaudeExtractorAdapterTest {

    private final BillClaudeExtractorAdapter adapter = new BillClaudeExtractorAdapter(JsonMapper.builder().build());

    private static String response(String json) {
        String escaped = json.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
        return "{\"stop_reason\":\"end_turn\",\"content\":[{\"type\":\"thinking\",\"thinking\":\"...\"},{\"type\":\"text\",\"text\":\"" + escaped + "\"}]}";
    }

    @Test
    @DisplayName("odpowiedź modelu zamieniana na rachunek: liczby, daty, strefy, jednostki")
    void parsesBill() {
        String json = """
                {"isBill":true,"number":"F/1/2026","periodFrom":"2026-09-12","periodTo":"2026-11-11","tariffName":"G11",
                 "ppe":null,"consumptionKwh":"672","netTotal":"601.22","vatTotal":null,"grossTotal":null,"exciseAmount":"3.36",
                 "annualKwh":"3996","priorPeriodKwh":"692",
                 "readings":[{"meterNumber":"56677797","zone":"ALL","date":"2026-09-30","current":"12521","previous":"12305",
                   "multiplier":"1","quantity":"216","losses":"0","method":"Zdalny"}],
                 "lines":[{"category":"SALE","name":"Energia elektryczna czynna","zone":"ALL","date":"2026-09-30","unit":"PER_KWH",
                   "quantity":"216","unitPriceNet":"0.5030","netAmount":"108.65","vatRate":"23"}],
                 "notes":[]}""";

        ParsedBill parsed = adapter.parseResponse(response(json));

        Bill bill = parsed.bill();
        assertThat(bill.getPeriodFrom()).isEqualTo(LocalDate.of(2026, 9, 12));
        assertThat(bill.getConsumptionKwh()).isEqualByComparingTo("672");
        assertThat(bill.getVatTotal()).isNull();
        assertThat(bill.getReadings().getFirst().getCurrentKwh()).isEqualByComparingTo(new BigDecimal("12521"));
        BillLine line = bill.getLines().getFirst();
        assertThat(line.getCategory()).isEqualTo(EnergyCategory.SALE);
        assertThat(line.getUnit()).isEqualTo(BillingUnit.PER_KWH);
        assertThat(line.getUnitPriceNet().getNumberStripped()).isEqualByComparingTo("0.5030");
    }

    @Test
    @DisplayName("nie rachunek / odmowa - czytelne błędy")
    void notABill() {
        assertThatThrownBy(() -> adapter.parseResponse(response("{\"isBill\":false,\"readings\":[],\"lines\":[],\"notes\":[]}")))
                .isInstanceOf(EnergyNotValidException.class);
    }

    @Test
    @DisplayName("typ pliku z rozszerzenia, gdy przeglądarka go nie podała")
    void mediaType() {
        assertThat(BillClaudeExtractorAdapter.mediaType(new BillDocument(new byte[0], "application/octet-stream", "Faktura.PDF")))
                .isEqualTo("application/pdf");
        assertThat(BillClaudeExtractorAdapter.mediaType(new BillDocument(new byte[0], "image/jpg", "x"))).isEqualTo("image/jpeg");
    }
}
