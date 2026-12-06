package net.focik.homeoffice.finance.domain.loan;

import lombok.Builder;
import lombok.Getter;
import lombok.ToString;
import net.focik.homeoffice.finance.domain.payment.Installment;
import net.focik.homeoffice.utils.share.PaymentStatus;
import org.javamoney.moneta.Money;

import java.time.LocalDate;

@Builder(toBuilder = true)
@Getter
@ToString
public class LoanInstallment implements Installment {
    private int idLoanInstallment;
    private int idLoan;
    private int installmentNumber;
    private Money installmentAmountToPay;
    private Money installmentAmountPaid;
    private LocalDate paymentDeadline;
    private LocalDate paymentDate;
    private PaymentStatus paymentStatus;
    /** Rata kapitałowa wg harmonogramu banku (null dla rat wyliczonych). */
    private Money principalAmount;
    /** Rata odsetkowa wg harmonogramu banku (null dla rat wyliczonych). */
    private Money interestAmount;
    /** Saldo kredytu po zapłacie tej raty wg harmonogramu banku (null dla rat wyliczonych). */
    private Money balanceAfter;

    @Override
    public LocalDate getDeadLineDate() {
        return paymentDeadline;
    }

}
