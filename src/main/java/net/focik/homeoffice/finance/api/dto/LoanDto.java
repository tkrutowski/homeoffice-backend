package net.focik.homeoffice.finance.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.*;
import net.focik.homeoffice.finance.domain.loan.InterestRateType;
import net.focik.homeoffice.finance.domain.loan.ScheduleSource;
import net.focik.homeoffice.utils.share.PaymentStatus;

import java.time.LocalDate;
import java.util.List;

@NoArgsConstructor
@AllArgsConstructor
@Builder
@Getter
@ToString
public class LoanDto {
    private int id;
    private BankDto bank;
    private int idUser;
    private String name;
    private Number amount;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd", timezone = "Europe/Warsaw")
    private LocalDate date;
    private String loanNumber;
    private String accountNumber;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd", timezone = "Europe/Warsaw")
    private LocalDate firstPaymentDate;
    private int numberOfInstallments;
    private Number installmentAmount;
    private PaymentStatus loanStatus;
    private Number loanCost;//prowizja itp
    /** Prowizja doliczona do kredytu (w ratach) - inaczej zapłacona osobno. */
    private boolean commissionFinanced;
    private String otherInfo;
    /** Oprocentowanie nominalne w procentach, opcjonalne. */
    private Number interestRate;
    private InterestRateType interestRateType;
    /** RRSO w procentach, opcjonalne. */
    private Number rrso;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd", timezone = "Europe/Warsaw")
    private LocalDate disbursementDate;
    private Number insuranceCost;
    /** Tylko do odczytu - ustawia backend (zapis z listą rat = BANK). */
    private ScheduleSource scheduleSource;
    private String amountToPay;
    private List<LoanInstallmentDto> installmentList;
}