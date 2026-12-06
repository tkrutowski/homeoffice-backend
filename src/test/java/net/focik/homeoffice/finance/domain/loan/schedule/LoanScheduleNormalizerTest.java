package net.focik.homeoffice.finance.domain.loan.schedule;

import net.focik.homeoffice.finance.domain.exception.LoanNotValidException;
import net.focik.homeoffice.finance.domain.loan.InterestRateType;
import net.focik.homeoffice.finance.domain.loan.LoanInstallment;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoanScheduleNormalizerTest {

    private static ExtractedScheduleRow row(String date, String amount, String principal, String interest, String balance) {
        return new ExtractedScheduleRow(LocalDate.parse(date), dec(amount), dec(principal), dec(interest), dec(balance));
    }

    private static BigDecimal dec(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    private static LoanScheduleExtraction extraction(List<ExtractedScheduleRow> rows) {
        return new LoanScheduleExtraction(true, rows, null, null, null, null, null, List.of());
    }

    private static Money pln(String value) {
        return Money.of(new BigDecimal(value), "PLN");
    }

    /** Inbank: wiersz 0 = wypłata, „Zadłużenie” to saldo SPRZED raty. Kredyt 600 zł w 3 ratach (dane uproszczone). */
    private static List<ExtractedScheduleRow> inbankLike() {
        return List.of(
                row("2024-04-19", "0", "0", "0", "600.00"),
                row("2024-06-15", "210.00", "190.00", "20.00", "600.00"),
                row("2024-07-15", "210.00", "200.00", "10.00", "410.00"),
                row("2024-08-15", "215.00", "210.00", "5.00", "210.00"));
    }

    @Test
    @DisplayName("balance before payment (Inbank) is detected and converted to balance after payment")
    void normalize_ShouldConvertBalanceBeforePayment() {
        ParsedLoanSchedule parsed = LoanScheduleNormalizer.normalize(extraction(inbankLike()), new BigDecimal("600"));

        assertThat(parsed.balanceBeforePayment()).isTrue();
        assertThat(parsed.disbursementDate()).isEqualTo(LocalDate.of(2024, 4, 19));
        assertThat(parsed.installments()).extracting(LoanInstallment::getInstallmentNumber).containsExactly(1, 2, 3);
        assertThat(parsed.installments()).extracting(LoanInstallment::getBalanceAfter)
                .containsExactly(pln("410.00"), pln("210.00"), pln("0.00"));
        assertThat(parsed.warnings()).isEmpty();
    }

    @Test
    @DisplayName("balance after payment (Millennium) is kept, out-of-order and duplicated rows are fixed")
    void normalize_ShouldKeepBalanceAfterPayment_AndDropDuplicates() {
        List<ExtractedScheduleRow> rows = new ArrayList<>(List.of(
                row("2029-10-15", "964.28", "942.09", "22.19", "1008.48"),
                row("2029-11-15", "1020.34", "1008.48", "11.86", "0.00"),
                row("2029-09-15", "964.28", "930.42", "33.86", "1950.57"),
                // drugi zrzut ekranu zaczyna się od ostatniego wiersza pierwszego
                row("2029-10-15", "964.28", "942.09", "22.19", "1008.48")));

        ParsedLoanSchedule parsed = LoanScheduleNormalizer.normalize(extraction(rows), null);

        assertThat(parsed.balanceBeforePayment()).isFalse();
        assertThat(parsed.installments()).hasSize(3);
        assertThat(parsed.installments().get(0).getPaymentDeadline()).isEqualTo(LocalDate.of(2029, 9, 15));
        assertThat(parsed.installments().get(2).getInstallmentAmountToPay()).isEqualTo(pln("1020.34"));
        assertThat(parsed.warnings()).isEmpty();
        assertThat(parsed.notes()).containsExactly("Pominięto powtórzone wiersze: 1.");
    }

    @Test
    @DisplayName("a missing row (e.g. between two screenshots) produces balance and date-gap warnings")
    void normalize_ShouldWarnAboutMissingRow() {
        // Millennium 2028: brak raty z 15.10.2028 na zrzutach
        List<ExtractedScheduleRow> rows = List.of(
                row("2028-09-15", "964.28", "808.83", "155.45", "12451.50"),
                row("2028-11-15", "964.28", "827.97", "136.31", "10800.50"));

        ParsedLoanSchedule parsed = LoanScheduleNormalizer.normalize(extraction(rows), null);

        assertThat(parsed.warnings())
                .anyMatch(w -> w.startsWith("Saldo po racie nr 2 nie zgadza się"))
                .anyMatch(w -> w.contains("prawdopodobnie brakuje raty"))
                .anyMatch(w -> w.startsWith("Saldo po ostatniej racie"));
    }

    @Test
    @DisplayName("checks split, principal sum and passes model notes and interest rate type through")
    void normalize_ShouldReportSplitAndPrincipalSumMismatch() {
        List<ExtractedScheduleRow> rows = List.of(
                row("2026-12-15", "500.00", "400.00", "90.00", "600.00"),
                row("2027-01-15", "610.00", "600.00", "10.00", "0.00"));
        LoanScheduleExtraction extraction = new LoanScheduleExtraction(true, rows, new BigDecimal("1000"),
                new BigDecimal("9.5"), "variable", null, null, List.of("Nieczytelna kwota w wierszu 7."));

        ParsedLoanSchedule parsed = LoanScheduleNormalizer.normalize(extraction, new BigDecimal("1200"));

        assertThat(parsed.interestRateType()).isEqualTo(InterestRateType.VARIABLE);
        assertThat(parsed.interestRate()).isEqualByComparingTo("9.5");
        assertThat(parsed.warnings())
                .anyMatch(w -> w.startsWith("Rata nr 1: kapitał + odsetki"))
                .anyMatch(w -> w.startsWith("Suma rat kapitałowych"));
        assertThat(parsed.notes()).containsExactly("Nieczytelna kwota w wierszu 7.");
    }

    @Test
    @DisplayName("no schedule in the document is rejected")
    void normalize_ShouldReject_WhenNoSchedule() {
        LoanScheduleExtraction none = new LoanScheduleExtraction(false, List.of(), null, null, null, null, null, List.of());

        assertThatThrownBy(() -> LoanScheduleNormalizer.normalize(none, null))
                .isInstanceOf(LoanNotValidException.class);
    }
}
