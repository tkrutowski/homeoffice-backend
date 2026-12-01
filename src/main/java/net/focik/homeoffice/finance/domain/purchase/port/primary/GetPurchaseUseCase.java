package net.focik.homeoffice.finance.domain.purchase.port.primary;

import net.focik.homeoffice.finance.domain.purchase.Purchase;
import net.focik.homeoffice.utils.share.PaymentStatus;
import org.springframework.data.domain.Page;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface GetPurchaseUseCase {

    Purchase findById(int idPurchase);

    List<Purchase> findAllById(List<Integer> ids);

    List<Purchase> findByLoan(int idLoan);

    /** Zakup na karcie, ktorym zaplacono dana rate kredytu (zob. {@code Purchase.idLoanInstallment}). */
    Optional<Purchase> findByLoanInstallment(int idLoanInstallment);

    /** Zakup na karcie, ktorym zaplacono dana rate oplaty (zob. {@code Purchase.idFeeInstallment}). */
    Optional<Purchase> findByFeeInstallment(int idFeeInstallment);

    List<Purchase> findByUser(String userName, PaymentStatus paymentStatus, LocalDate date);

    List<Purchase> findByCard(int idCard);

    Map<LocalDate, List<Purchase>> findByUserMap(String userName, PaymentStatus paymentStatus, LocalDate date);

    Map<LocalDate, List<Purchase>> findByUserMap(Integer userId, PaymentStatus paymentStatus, LocalDate date);

    Map<LocalDate, List<Purchase>> findCurrent(int userId);

    List<Purchase> getPurchasesByFirm(Integer idFirm);

    Page<Purchase> findPurchasesPageableWithFilters(int page, int size, String sortField, String sortDirection, String globalFilter, Integer userId, String name, LocalDate purchaseDate, String dateComparisonType, PaymentStatus status, Integer idFirm, Integer idCard);

    Number getTotalSumToPay();
}