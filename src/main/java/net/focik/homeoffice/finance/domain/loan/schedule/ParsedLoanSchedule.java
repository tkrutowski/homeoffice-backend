package net.focik.homeoffice.finance.domain.loan.schedule;

import net.focik.homeoffice.finance.domain.loan.InterestRateType;
import net.focik.homeoffice.finance.domain.loan.LoanInstallment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Harmonogram gotowy do podglądu i zapisu: raty numerowane od 1 wg daty, saldo zawsze PO racie.
 *
 * @param balanceBeforePayment dokument podawał saldo sprzed raty (np. Inbank) - przeliczone na saldo po racie
 * @param warnings             wyniki kontroli (po polsku) - do pokazania przed zapisem, nie blokują; frontend
 *                             liczy je od nowa po edycji wiersza
 * @param notes                uwagi z samego odczytu (powtórzone wiersze, nieczytelne komórki wg modelu)
 */
public record ParsedLoanSchedule(List<LoanInstallment> installments, BigDecimal loanAmount, BigDecimal interestRate,
                                 InterestRateType interestRateType, BigDecimal rrso, LocalDate disbursementDate,
                                 boolean balanceBeforePayment, List<String> warnings,
                                 List<String> notes) {
}
