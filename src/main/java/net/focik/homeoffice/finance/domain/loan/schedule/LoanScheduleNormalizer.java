package net.focik.homeoffice.finance.domain.loan.schedule;

import net.focik.homeoffice.finance.domain.exception.LoanNotValidException;
import net.focik.homeoffice.finance.domain.loan.InterestRateType;
import net.focik.homeoffice.finance.domain.loan.LoanInstallment;
import net.focik.homeoffice.utils.share.PaymentStatus;
import org.javamoney.moneta.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Z surowego odczytu modelu robi harmonogram do zapisu - deterministycznie, bez AI:
 * <ul>
 *     <li>pomija wiersz wypłaty (rata 0, np. wiersz „0” w harmonogramie Inbanku) - jego data to data wypłaty,</li>
 *     <li>sortuje po dacie, usuwa powtórzone wiersze (nakładające się zrzuty ekranu), numeruje od 1,</li>
 *     <li>rozpoznaje, czy saldo w dokumencie jest sprzed raty (Inbank: „Zadłużenie”) czy po racie (Millennium:
 *     „Saldo”) - po ciągłości salda - i zawsze zapisuje saldo po racie,</li>
 *     <li>sprawdza: kapitał + odsetki = rata, ciągłość salda, saldo 0 na końcu, suma kapitału = oczekiwana kwota,
 *     odstępy między terminami (brakujący wiersz) - wynik to ostrzeżenia, nie błędy.</li>
 * </ul>
 */
public final class LoanScheduleNormalizer {

    private static final BigDecimal CENT = new BigDecimal("0.01");
    /** Tolerancja ciągłości salda - zaokrąglenia banku. */
    private static final BigDecimal BALANCE_TOLERANCE = new BigDecimal("0.02");
    private static final BigDecimal PRINCIPAL_SUM_TOLERANCE = new BigDecimal("0.05");
    /** Odstęp między terminami, powyżej którego zakładamy brakujący wiersz (raty miesięczne). */
    private static final long MAX_DAYS_BETWEEN_INSTALLMENTS = 40;
    private static final int MAX_MESSAGES_PER_CHECK = 5;
    private static final Locale PL = Locale.forLanguageTag("pl-PL");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private LoanScheduleNormalizer() {
    }

    public static ParsedLoanSchedule normalize(LoanScheduleExtraction extraction, BigDecimal expectedPrincipal) {
        if (extraction == null || !extraction.isSchedule() || extraction.rows() == null || extraction.rows().isEmpty())
            throw new LoanNotValidException("Nie znaleziono harmonogramu rat w przesłanych danych.");

        List<String> warnings = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        LocalDate disbursementDate = extraction.disbursementDate();

        List<ExtractedScheduleRow> rows = new ArrayList<>();
        for (ExtractedScheduleRow row : extraction.rows()) {
            if (row == null || row.date() == null)
                continue;
            if (row.amount() == null || row.amount().signum() <= 0) {
                // wiersz wypłaty (rata 0) - jego data to data wypłaty, jeśli dokument nie podał jej osobno
                if (disbursementDate == null)
                    disbursementDate = row.date();
                continue;
            }
            rows.add(row);
        }
        rows.sort(Comparator.comparing(ExtractedScheduleRow::date));
        rows = withoutDuplicates(rows, notes);
        if (rows.isEmpty())
            throw new LoanNotValidException("Nie znaleziono harmonogramu rat w przesłanych danych.");

        boolean balanceBeforePayment = isBalanceBeforePayment(rows);
        List<LoanInstallment> installments = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            ExtractedScheduleRow row = rows.get(i);
            BigDecimal balanceAfter = row.balance();
            if (balanceBeforePayment && balanceAfter != null && row.principal() != null)
                balanceAfter = balanceAfter.subtract(row.principal());
            installments.add(LoanInstallment.builder()
                    .installmentNumber(i + 1)
                    .paymentDeadline(row.date())
                    .installmentAmountToPay(money(row.amount()))
                    .installmentAmountPaid(Money.of(0, "PLN"))
                    .paymentStatus(PaymentStatus.TO_PAY)
                    .principalAmount(money(row.principal()))
                    .interestAmount(money(row.interest()))
                    .balanceAfter(money(balanceAfter))
                    .build());
        }

        checkSplit(installments, warnings);
        checkBalance(installments, warnings);
        checkPrincipalSum(installments, expectedPrincipal, warnings);
        checkDateGaps(installments, warnings);
        if (extraction.notes() != null)
            extraction.notes().stream().filter(Objects::nonNull).filter(n -> !n.isBlank()).forEach(notes::add);

        return new ParsedLoanSchedule(installments, extraction.loanAmount(), extraction.interestRate(),
                interestRateType(extraction.interestRateType()), extraction.rrso(), disbursementDate,
                balanceBeforePayment, warnings, notes);
    }

    /** Ten sam termin i kwota dwa razy = powtórzony wiersz (np. nakładające się zrzuty ekranu). */
    private static List<ExtractedScheduleRow> withoutDuplicates(List<ExtractedScheduleRow> rows, List<String> notes) {
        List<ExtractedScheduleRow> result = new ArrayList<>();
        int duplicates = 0;
        for (ExtractedScheduleRow row : rows) {
            ExtractedScheduleRow previous = result.isEmpty() ? null : result.get(result.size() - 1);
            if (previous != null && previous.date().equals(row.date())) {
                if (previous.amount().compareTo(row.amount()) == 0) {
                    duplicates++;
                    continue;
                }
                notes.add("Dwie różne raty z terminem " + DATE.format(row.date()) + " - sprawdź harmonogram.");
            }
            result.add(row);
        }
        if (duplicates > 0)
            notes.add("Pominięto powtórzone wiersze: " + duplicates + ".");
        return result;
    }

    /**
     * Saldo sprzed raty, gdy ciągłość „saldo − kapitał = następne saldo” pasuje lepiej niż „poprzednie saldo −
     * kapitał = saldo”. Ostatni wiersz liczy się do obu: po racie saldo 0, przed ratą saldo = kapitał.
     */
    static boolean isBalanceBeforePayment(List<ExtractedScheduleRow> rows) {
        int after = 0;
        int before = 0;
        for (int i = 0; i < rows.size(); i++) {
            ExtractedScheduleRow row = rows.get(i);
            if (row.balance() == null || row.principal() == null)
                continue;
            if (i > 0 && rows.get(i - 1).balance() != null
                    && close(rows.get(i - 1).balance().subtract(row.principal()), row.balance(), BALANCE_TOLERANCE))
                after++;
            if (i < rows.size() - 1 && rows.get(i + 1).balance() != null
                    && close(row.balance().subtract(row.principal()), rows.get(i + 1).balance(), BALANCE_TOLERANCE))
                before++;
            if (i == rows.size() - 1) {
                if (close(row.balance(), BigDecimal.ZERO, BALANCE_TOLERANCE))
                    after++;
                if (close(row.balance(), row.principal(), BALANCE_TOLERANCE))
                    before++;
            }
        }
        return before > after;
    }

    private static void checkSplit(List<LoanInstallment> installments, List<String> warnings) {
        List<String> mismatches = new ArrayList<>();
        int withoutSplit = 0;
        for (LoanInstallment installment : installments) {
            if (installment.getPrincipalAmount() == null || installment.getInterestAmount() == null) {
                withoutSplit++;
                continue;
            }
            BigDecimal sum = number(installment.getPrincipalAmount()).add(number(installment.getInterestAmount()));
            BigDecimal amount = number(installment.getInstallmentAmountToPay());
            if (!close(sum, amount, CENT))
                mismatches.add("Rata nr " + installment.getInstallmentNumber() + ": kapitał + odsetki = " + pln(sum)
                        + ", a rata to " + pln(amount) + ".");
        }
        addLimited(warnings, mismatches);
        if (withoutSplit > 0 && withoutSplit < installments.size())
            warnings.add("Raty bez rozbicia na kapitał i odsetki: " + withoutSplit + ".");
    }

    private static void checkBalance(List<LoanInstallment> installments, List<String> warnings) {
        List<String> breaks = new ArrayList<>();
        for (int i = 1; i < installments.size(); i++) {
            LoanInstallment previous = installments.get(i - 1);
            LoanInstallment current = installments.get(i);
            if (previous.getBalanceAfter() == null || current.getBalanceAfter() == null || current.getPrincipalAmount() == null)
                continue;
            BigDecimal expected = number(previous.getBalanceAfter()).subtract(number(current.getPrincipalAmount()));
            BigDecimal actual = number(current.getBalanceAfter());
            if (!close(expected, actual, BALANCE_TOLERANCE))
                breaks.add("Saldo po racie nr " + current.getInstallmentNumber() + " nie zgadza się z poprzednim (różnica "
                        + pln(expected.subtract(actual).abs()) + ") - może brakować wiersza.");
        }
        addLimited(warnings, breaks);

        LoanInstallment last = installments.get(installments.size() - 1);
        if (last.getBalanceAfter() != null && !close(number(last.getBalanceAfter()), BigDecimal.ZERO, BALANCE_TOLERANCE))
            warnings.add("Saldo po ostatniej racie to " + pln(number(last.getBalanceAfter()))
                    + ", a nie 0 - harmonogram może być niepełny.");
    }

    private static void checkPrincipalSum(List<LoanInstallment> installments, BigDecimal expectedPrincipal,
                                          List<String> warnings) {
        if (expectedPrincipal == null || expectedPrincipal.signum() <= 0)
            return;
        if (installments.stream().anyMatch(i -> i.getPrincipalAmount() == null))
            return;
        BigDecimal sum = installments.stream()
                .map(i -> number(i.getPrincipalAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (!close(sum, expectedPrincipal, PRINCIPAL_SUM_TOLERANCE))
            warnings.add("Suma rat kapitałowych (" + pln(sum) + ") różni się od kwoty kredytu (" + pln(expectedPrincipal)
                    + ") o " + pln(sum.subtract(expectedPrincipal).abs()) + ".");
    }

    private static void checkDateGaps(List<LoanInstallment> installments, List<String> warnings) {
        List<String> gaps = new ArrayList<>();
        for (int i = 1; i < installments.size(); i++) {
            LocalDate previous = installments.get(i - 1).getPaymentDeadline();
            LocalDate current = installments.get(i).getPaymentDeadline();
            if (ChronoUnit.DAYS.between(previous, current) > MAX_DAYS_BETWEEN_INSTALLMENTS)
                gaps.add("Między ratą nr " + i + " (" + DATE.format(previous) + ") a nr " + (i + 1) + " ("
                        + DATE.format(current) + ") prawdopodobnie brakuje raty.");
        }
        addLimited(warnings, gaps);
    }

    private static void addLimited(List<String> warnings, List<String> messages) {
        messages.stream().limit(MAX_MESSAGES_PER_CHECK).forEach(warnings::add);
        if (messages.size() > MAX_MESSAGES_PER_CHECK)
            warnings.add("… i " + (messages.size() - MAX_MESSAGES_PER_CHECK) + " podobnych.");
    }

    private static InterestRateType interestRateType(String value) {
        if (value == null)
            return null;
        try {
            return InterestRateType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean close(BigDecimal a, BigDecimal b, BigDecimal tolerance) {
        return a.subtract(b).abs().compareTo(tolerance) <= 0;
    }

    private static Money money(BigDecimal value) {
        return value == null ? null : Money.of(value.setScale(2, RoundingMode.HALF_UP), "PLN");
    }

    private static BigDecimal number(Money money) {
        return money.getNumberStripped();
    }

    private static String pln(BigDecimal value) {
        return String.format(PL, "%,.2f zł", value);
    }
}
