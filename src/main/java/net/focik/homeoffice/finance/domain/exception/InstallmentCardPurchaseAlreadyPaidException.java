package net.focik.homeoffice.finance.domain.exception;

import net.focik.homeoffice.utils.exceptions.ObjectNotValidException;

/**
 * Rata (kredytu albo oplaty) zostala zaplacona karta, a zakup na karcie, ktory ja reprezentuje, jest juz
 * splacony (wydatek zaksiegowany) - cofniecie platnosci raty rozjechaloby sie z historia transakcji.
 */
public class InstallmentCardPurchaseAlreadyPaidException extends ObjectNotValidException {

    public static InstallmentCardPurchaseAlreadyPaidException forLoan(int idLoanInstallment, Integer idPurchase) {
        return new InstallmentCardPurchaseAlreadyPaidException("Loan", idLoanInstallment, idPurchase);
    }

    public static InstallmentCardPurchaseAlreadyPaidException forFee(int idFeeInstallment, Integer idPurchase) {
        return new InstallmentCardPurchaseAlreadyPaidException("Fee", idFeeInstallment, idPurchase);
    }

    private InstallmentCardPurchaseAlreadyPaidException(String kind, int idInstallment, Integer idPurchase) {
        super(kind + " installment with id = " + idInstallment + " was paid with card purchase id = " + idPurchase
                + ", which is already repaid - the installment payment can't be reverted");
    }
}
