package net.focik.homeoffice.finance.domain.loan;

import lombok.*;
import net.focik.homeoffice.finance.domain.bank.Bank;
import net.focik.homeoffice.finance.domain.payment.FinancialTransaction;
import net.focik.homeoffice.finance.domain.payment.Payment;
import net.focik.homeoffice.utils.share.PaymentStatus;
import net.focik.homeoffice.utils.share.PaymentType;
import org.javamoney.moneta.Money;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@ToString
public class Loan implements FinancialTransaction {

    private int id;
    private Bank bank;
    private int idUser;
    private String name;
    private Money amount;
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate date;
    private String loanNumber;
    private String accountNumber;
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate firstPaymentDate;
    private Integer numberOfInstallments;
    private Money installmentAmount;
    private PaymentStatus loanStatus;
    private Money loanCost;//prowizja itp
    /** Prowizja doliczona do kredytu (spłacana w ratach) - inaczej zapłacona osobno. */
    private boolean commissionFinanced;
    private String otherInfo;
    /** Oprocentowanie nominalne w procentach (np. 9.5), opcjonalne. */
    private BigDecimal interestRate;
    private InterestRateType interestRateType;
    /** RRSO w procentach, opcjonalne. */
    private BigDecimal rrso;
    /** Data wypłaty kredytu (bywa późniejsza niż data umowy), opcjonalna. */
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate disbursementDate;
    /** Koszt ubezpieczenia kredytu, opcjonalny. */
    private Money insuranceCost;
    private ScheduleSource scheduleSource;
    private List<LoanInstallment> installments;

    public void addLoanInstallment(List<LoanInstallment> loanInstallments) {
        this.installments = loanInstallments;
    }

    public void changeLoanStatus(PaymentStatus loanStatus) {
        this.loanStatus = loanStatus;
    }

    @Override
    public Payment getPayment() {
        return Payment.builder()
                .id(id)
                .idUser(idUser)
                .name(name)
                .paymentDay(firstPaymentDate.getDayOfMonth())
                .paymentType(PaymentType.LOAN)
                .paymentStatus(loanStatus)
                .installments(installments)
                .idIssuer(bank.getId())
                .build();
    }
}