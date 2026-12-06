package net.focik.homeoffice.finance.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.*;
import net.focik.homeoffice.finance.domain.loan.InterestRateType;

import java.time.LocalDate;
import java.util.List;

/**
 * Odczytany harmonogram z banku do podglądu (nic nie jest zapisane). Raty od 1 wg daty, saldo zawsze po racie;
 * zapis: {@code POST /loan} z tą listą w {@code installmentList} albo {@code PUT /loan/{id}/schedule}.
 */
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Getter
@ToString
public class ParsedLoanScheduleDto {
    private List<LoanInstallmentDto> installmentList;
    private Number loanAmount;
    private Number interestRate;
    private InterestRateType interestRateType;
    private Number rrso;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd", timezone = "Europe/Warsaw")
    private LocalDate disbursementDate;
    /** Dokument podawał saldo sprzed raty (np. Inbank) - przeliczone na saldo po racie. */
    private boolean balanceBeforePayment;
    /** Wyniki kontroli po polsku - pokazać przed zapisem. */
    private List<String> warnings;
    /** Uwagi z odczytu (powtórzone wiersze, nieczytelne komórki) - nie zależą od edycji rat. */
    private List<String> notes;
}
