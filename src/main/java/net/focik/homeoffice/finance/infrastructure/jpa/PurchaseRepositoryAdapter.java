package net.focik.homeoffice.finance.infrastructure.jpa;

import lombok.AllArgsConstructor;
import net.focik.homeoffice.finance.domain.loanproposal.LoanProposalStatus;
import net.focik.homeoffice.finance.domain.purchase.Purchase;
import net.focik.homeoffice.finance.domain.purchase.port.secondary.PurchaseRepository;
import net.focik.homeoffice.finance.infrastructure.dto.PurchaseDbDto;
import net.focik.homeoffice.finance.infrastructure.mapper.JpaPurchaseMapper;
import net.focik.homeoffice.utils.share.PaymentStatus;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Repository
@Primary
@AllArgsConstructor
class PurchaseRepositoryAdapter implements PurchaseRepository {

    PurchaseDtoRepository purchaseDtoRepository;
    LoanProposalDtoRepository loanProposalDtoRepository;
    JpaPurchaseMapper mapper;


    @Override
    public Purchase savePurchase(Purchase purchase) {
        if (purchase.getId() == 0){
            purchase.setId(null);
        }
        PurchaseDbDto saved = purchaseDtoRepository.save(mapper.toDto(purchase));
        return mapper.toDomain(saved);
    }

    @Override
    public Optional<Purchase> findPurchaseById(Integer id) {
        Optional<PurchaseDbDto> byId = purchaseDtoRepository.findById(id);
        return byId.map(purchaseDbDto -> mapper.toDomain(purchaseDbDto));
    }

    @Override
    public List<Purchase> findAllById(List<Integer> ids) {
        return purchaseDtoRepository.findAllById(ids).stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public List<Purchase> findAllByLoan(Integer idLoan) {
        return purchaseDtoRepository.findAllByIdLoan(idLoan).stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public Optional<Purchase> findByLoanInstallment(Integer idLoanInstallment) {
        return purchaseDtoRepository.findFirstByIdLoanInstallment(idLoanInstallment).map(mapper::toDomain);
    }

    @Override
    public Optional<Purchase> findByFeeInstallment(Integer idFeeInstallment) {
        return purchaseDtoRepository.findFirstByIdFeeInstallment(idFeeInstallment).map(mapper::toDomain);
    }

    @Override
    public List<Purchase> findPurchaseByUserId(Integer idUser) {
        return purchaseDtoRepository.findAllByIdUser(idUser).stream()
                .map(loanDto -> mapper.toDomain(loanDto))
                .collect(Collectors.toList());
    }

    @Override
    public List<Purchase> findPurchaseByUserAndStatus(Integer idUser, PaymentStatus status) {
        return purchaseDtoRepository.findAllByIdUserAndPaymentStatus(idUser, status).stream()
                .map(loanDto -> mapper.toDomain(loanDto))
                .collect(Collectors.toList());
    }

    @Override
    public List<Purchase> findPurchaseByUserIdAndDeadline(Integer idUser, LocalDate deadline) {
        return purchaseDtoRepository.findAllByIdUserAndPaymentDeadline(idUser, deadline).stream()
                .map(loanDto -> mapper.toDomain(loanDto))
                .collect(Collectors.toList());
    }

    @Override
    public List<Purchase> findAll() {
        return purchaseDtoRepository.findAll().stream()
                .map(loanDto -> mapper.toDomain(loanDto))
                .collect(Collectors.toList());
    }

    @Override
    public List<Purchase> findAllByCard(Integer idCard) {
        return purchaseDtoRepository.findAllByIdCard(idCard).stream()
                .map(loanDto -> mapper.toDomain(loanDto))
                .collect(Collectors.toList());
    }

    @Override
    public List<Purchase> findAllByFirm(Integer idFirm) {
        return purchaseDtoRepository.findAllByIdFirm(idFirm).stream()
                .map(loanDto -> mapper.toDomain(loanDto))
                .collect(Collectors.toList());
    }

    @Override
    public void deletePurchaseById(int idLoan) {
        loanProposalDtoRepository.detachPurchase(idLoan, LoanProposalStatus.EXTRACTED);
        purchaseDtoRepository.deleteById(idLoan);
    }

    @Override
    public Page<Purchase> findPurchaseWithFilters(String globalFilter, Integer userId, String name, LocalDate purchaseDate, String dateComparisonType, PaymentStatus status, Integer idFirm, Integer idCard, Pageable pageable) {
        Page<PurchaseDbDto> purchasePage = purchaseDtoRepository.findPurchaseWithFilters(
                globalFilter, userId, name, purchaseDate, dateComparisonType, status, idFirm, idCard, pageable
        );

        return purchasePage.map(mapper::toDomain);
    }

    @Override
    public Number getTotalSumToPay() {
        return purchaseDtoRepository.getTotalSumToPay();
    }

    @Override
    public boolean existsByPurchaseDateAndAmountAndIdUser(LocalDate purchaseDate, BigDecimal amount, int idUser) {
        return purchaseDtoRepository.existsByPurchaseDateAndAmountAndIdUser(purchaseDate, amount, idUser);
    }

}