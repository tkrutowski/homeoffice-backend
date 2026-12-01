package net.focik.homeoffice.finance.domain.exception;

import net.focik.homeoffice.utils.exceptions.ObjectNotValidException;

/**
 * Rata zostala zaplacona karta, a zakup na karcie, ktory ja reprezentuje, jest juz splacony
 * (wydatek zaksiegowany) - cofniecie platnosci raty rozjechaloby sie z historia transakcji.
 */
public class LoanInstallmentCardPurchaseAlreadyPaidException extends ObjectNotValidException {
    public LoanInstallmentCardPurchaseAlreadyPaidException(int idLoanInstallment, Integer idPurchase) {
        super("Loan installment with id = " + idLoanInstallment + " was paid with card purchase id = " + idPurchase
                + ", which is already repaid - the installment payment can't be reverted");
    }
}
