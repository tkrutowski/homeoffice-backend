package net.focik.homeoffice.finance.domain.loan.port.primary;

import net.focik.homeoffice.finance.domain.loan.Loan;
import net.focik.homeoffice.finance.domain.loan.LoanInstallment;
import net.focik.homeoffice.utils.share.PaymentStatus;

import java.util.List;

public interface UpdateLoanUseCase {
    Loan updateLoanStatus(int idLoan, PaymentStatus loanStatus);

    Loan updateLoan(Loan loan);

    /**
     * Zastępuje harmonogram kredytu harmonogramem z banku - raty dopasowane po numerze, wpłaty zostają
     * (zob. {@code LoanService.replaceSchedule}).
     */
    Loan replaceLoanSchedule(int idLoan, List<LoanInstallment> schedule);

    /**
     * @param idCard karta kredytowa, którą zapłacono ratę (null = z konta) - zob. {@code LoanFacade}.
     */
    LoanInstallment updateLoanInstallment(LoanInstallment loanInstallment, Integer idCard);
}
