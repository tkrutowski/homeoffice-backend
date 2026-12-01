package net.focik.homeoffice.finance.domain.fee;

import net.focik.homeoffice.finance.api.mapper.ApiFeeMapper;
import net.focik.homeoffice.finance.domain.exception.FeeNotValidException;
import net.focik.homeoffice.finance.domain.exception.InstallmentCardPurchaseAlreadyPaidException;
import net.focik.homeoffice.finance.domain.firm.Firm;
import net.focik.homeoffice.finance.domain.purchase.Purchase;
import net.focik.homeoffice.finance.domain.purchase.port.primary.AddPurchaseUseCase;
import net.focik.homeoffice.finance.domain.purchase.port.primary.DeletePurchaseUseCase;
import net.focik.homeoffice.finance.domain.purchase.port.primary.GetPurchaseUseCase;
import net.focik.homeoffice.finance.infrastructure.dto.BankTransactionDbDto;
import org.javamoney.moneta.Money;
import org.mockito.ArgumentCaptor;
import net.focik.homeoffice.finance.infrastructure.jpa.BankTransactionDtoRepository;
import net.focik.homeoffice.userservice.domain.AppUser;
import net.focik.homeoffice.userservice.domain.UserFacade;
import net.focik.homeoffice.utils.share.PaymentStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Optional;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Kontrola dostepu w FeeFacade (na wzor LoanFacadeTest) - rozdzial READ_ALL / WRITE_ALL / DELETE_ALL
 * i ochrona przed dzialaniem na cudzych oplatach bez odpowiedniego uprawnienia.
 */
@ExtendWith(MockitoExtension.class)
class FeeFacadeTest {

    @Mock
    private FeeService feeService;
    @Mock
    private UserFacade userFacade;
    @Mock
    private BankTransactionDtoRepository bankTransactionRepository;
    @Mock
    private ApiFeeMapper apiFeeMapper;
    @Mock
    private GetPurchaseUseCase getPurchaseUseCase;
    @Mock
    private AddPurchaseUseCase addPurchaseUseCase;
    @Mock
    private DeletePurchaseUseCase deletePurchaseUseCase;

    private FeeFacade feeFacade;

    @BeforeEach
    void setUp() {
        feeFacade = new FeeFacade(feeService, userFacade, bankTransactionRepository, apiFeeMapper,
                getPurchaseUseCase, addPurchaseUseCase, deletePurchaseUseCase);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String username, String... authorities) {
        List<GrantedAuthority> grantedAuthorities = Arrays.stream(authorities)
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, null, grantedAuthorities));
    }

    // ---- getFeeById (READ) ----

    @Test
    @DisplayName("getFeeById should return the fee without an ownership check when there is no authentication context")
    void getFeeById_ShouldReturnFee_WhenNoAuthenticationContext() {
        Fee fee = Fee.builder().id(1).idUser(5).build();
        when(feeService.findFeeById(1, true)).thenReturn(fee);

        Fee result = feeFacade.getFeeById(1, true);

        assertThat(result).isEqualTo(fee);
        verify(userFacade, never()).findUserByUsername(any());
    }

    @Test
    @DisplayName("getFeeById should return the fee when the requesting user is its owner")
    void getFeeById_ShouldReturnFee_WhenRequestingUserIsOwner() {
        authenticateAs("john", "ROLE_FINANCE");
        Fee fee = Fee.builder().id(1).idUser(7).build();
        when(feeService.findFeeById(1, true)).thenReturn(fee);
        when(userFacade.findUserByUsername("john")).thenReturn(AppUser.builder().id(7L).build());

        Fee result = feeFacade.getFeeById(1, true);

        assertThat(result).isEqualTo(fee);
    }

    @Test
    @DisplayName("getFeeById should throw access denied when the requesting user is not the owner and lacks READ_ALL")
    void getFeeById_ShouldThrowAccessDenied_WhenRequestingUserIsNotOwnerAndHasNoReadAllPrivilege() {
        authenticateAs("john", "ROLE_FINANCE");
        Fee fee = Fee.builder().id(1).idUser(7).build();
        when(feeService.findFeeById(1, true)).thenReturn(fee);
        when(userFacade.findUserByUsername("john")).thenReturn(AppUser.builder().id(99L).build());

        assertThatThrownBy(() -> feeFacade.getFeeById(1, true))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("getFeeById should return any fee, even someone else's, when the user has the READ_ALL authority")
    void getFeeById_ShouldReturnAnyFee_WhenUserHasReadAllAuthority() {
        authenticateAs("admin", "FINANCE_FEE_READ_ALL");
        Fee fee = Fee.builder().id(1).idUser(7).build();
        when(feeService.findFeeById(1, true)).thenReturn(fee);

        Fee result = feeFacade.getFeeById(1, true);

        assertThat(result).isEqualTo(fee);
        verify(userFacade, never()).findUserByUsername(any());
    }

    @Test
    @DisplayName("getFeeById should throw access denied when the user has only the WRITE_ALL authority")
    void getFeeById_ShouldThrowAccessDenied_WhenUserHasOnlyWriteAllAuthority() {
        // READ_ALL i WRITE_ALL to celowo osobne uprawnienia
        authenticateAs("john", "FINANCE_FEE_WRITE_ALL");
        Fee fee = Fee.builder().id(1).idUser(7).build();
        when(feeService.findFeeById(1, true)).thenReturn(fee);
        when(userFacade.findUserByUsername("john")).thenReturn(AppUser.builder().id(99L).build());

        assertThatThrownBy(() -> feeFacade.getFeeById(1, true))
                .isInstanceOf(AccessDeniedException.class);
    }

    // ---- getFeesByUser (endpoint /{idUser}/status) ----

    @Test
    @DisplayName("getFeesByUser should throw access denied when requesting another user's fees without READ_ALL")
    void getFeesByUser_ShouldThrowAccessDenied_WhenRequestingOtherUsersDataWithoutReadAllPrivilege() {
        authenticateAs("john", "ROLE_FINANCE");
        when(userFacade.findUserByUsername("john")).thenReturn(AppUser.builder().id(7L).build());

        assertThatThrownBy(() -> feeFacade.getFeesByUser(999, PaymentStatus.TO_PAY, true))
                .isInstanceOf(AccessDeniedException.class);

        verify(feeService, never()).findFeesByUser(anyInt(), any(), anyBoolean());
    }

    @Test
    @DisplayName("getFeesByUser should return the caller's own data when requesting their own id")
    void getFeesByUser_ShouldReturnOwnData_WhenRequestingOwnId() {
        authenticateAs("john", "ROLE_FINANCE");
        when(userFacade.findUserByUsername("john")).thenReturn(AppUser.builder().id(7L).build());
        when(feeService.findFeesByUser(7, PaymentStatus.TO_PAY, true)).thenReturn(List.of());

        List<Fee> result = feeFacade.getFeesByUser(7, PaymentStatus.TO_PAY, true);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("getFeesByUser should return another user's data when the requester has ROLE_ADMIN")
    void getFeesByUser_ShouldReturnAnyUsersData_WhenUserHasReadAllAuthority() {
        authenticateAs("admin", "ROLE_ADMIN");
        when(feeService.findFeesByUser(999, PaymentStatus.TO_PAY, true)).thenReturn(List.of());

        List<Fee> result = feeFacade.getFeesByUser(999, PaymentStatus.TO_PAY, true);

        assertThat(result).isEmpty();
        verify(userFacade, never()).findUserByUsername(any());
    }

    // ---- findFeesPageableWithFilters (/page) ----

    @Test
    @DisplayName("findFeesPageableWithFilters should override the requested idUser filter with the caller's own id when they lack READ_ALL")
    void findFeesPageableWithFilters_ShouldOverrideRequestedIdUser_WhenUserHasNoReadAllPrivilege() {
        authenticateAs("john", "ROLE_FINANCE");
        when(userFacade.findUserByUsername("john")).thenReturn(AppUser.builder().id(7L).build());
        when(feeService.findFeesPageableWithFilters(
                eq(0), eq(20), eq("date"), eq("DESC"), isNull(), isNull(), isNull(),
                isNull(), eq("EQUALS"), isNull(), eq("EQUALS"), isNull(), eq(7)))
                .thenReturn(Page.empty());

        feeFacade.findFeesPageableWithFilters(0, 20, "date", "DESC", null, null, null,
                null, "EQUALS", null, "EQUALS", null, 999);

        verify(feeService).findFeesPageableWithFilters(
                eq(0), eq(20), eq("date"), eq("DESC"), isNull(), isNull(), isNull(),
                isNull(), eq("EQUALS"), isNull(), eq("EQUALS"), isNull(), eq(7));
    }

    // ---- addFee (WRITE) ----

    @Test
    @DisplayName("addFee should override the requested idUser with the caller's own id when they lack WRITE_ALL")
    void addFee_ShouldOverrideRequestedIdUser_WhenUserHasNoWriteAllPrivilege() {
        authenticateAs("john", "ROLE_FINANCE");
        when(userFacade.findUserByUsername("john")).thenReturn(AppUser.builder().id(7L).build());
        Fee feeToAdd = Fee.builder().idUser(999).build();
        when(feeService.saveFee(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Fee result = feeFacade.addFee(feeToAdd);

        assertThat(result.getIdUser()).isEqualTo(7);
    }

    @Test
    @DisplayName("addFee should keep the requested idUser when the user has the WRITE_ALL authority")
    void addFee_ShouldKeepRequestedIdUser_WhenUserHasWriteAllAuthority() {
        authenticateAs("admin", "FINANCE_FEE_WRITE_ALL");
        Fee feeToAdd = Fee.builder().idUser(999).build();
        when(feeService.saveFee(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Fee result = feeFacade.addFee(feeToAdd);

        assertThat(result.getIdUser()).isEqualTo(999);
        verify(userFacade, never()).findUserByUsername(any());
    }

    // ---- updateFee / updateFeeStatus (WRITE) ----

    @Test
    @DisplayName("updateFee should throw access denied when the requesting user is not the owner and lacks WRITE_ALL")
    void updateFee_ShouldThrowAccessDenied_WhenRequestingUserIsNotOwnerAndHasNoWriteAllPrivilege() {
        authenticateAs("john", "ROLE_FINANCE");
        Fee existingFee = Fee.builder().id(1).idUser(7).build();
        when(feeService.findFeeById(1, false)).thenReturn(existingFee);
        when(userFacade.findUserByUsername("john")).thenReturn(AppUser.builder().id(99L).build());

        Fee feeToUpdate = Fee.builder().id(1).idUser(7).build();

        assertThatThrownBy(() -> feeFacade.updateFee(feeToUpdate))
                .isInstanceOf(AccessDeniedException.class);

        verify(feeService, never()).updateFee(any());
    }

    @Test
    @DisplayName("updateFee should override the idUser back to the owner when the owner tries to reassign the fee to someone else")
    void updateFee_ShouldOverrideRequestedIdUser_WhenOwnerTriesToReassignFeeToSomeoneElse() {
        authenticateAs("john", "ROLE_FINANCE");
        Fee existingFee = Fee.builder().id(1).idUser(7).build();
        when(feeService.findFeeById(1, false)).thenReturn(existingFee);
        when(userFacade.findUserByUsername("john")).thenReturn(AppUser.builder().id(7L).build());
        Fee feeToUpdate = Fee.builder().id(1).idUser(999).build();
        Fee updatedFee = Fee.builder().id(1).idUser(7).build();
        when(feeService.findFeeById(1, true)).thenReturn(updatedFee);

        Fee result = feeFacade.updateFee(feeToUpdate);

        assertThat(feeToUpdate.getIdUser()).isEqualTo(7);
        assertThat(result.getIdUser()).isEqualTo(7);
        verify(feeService).updateFee(feeToUpdate);
    }

    @Test
    @DisplayName("updateFeeStatus should throw access denied when the requesting user is not the owner and lacks WRITE_ALL")
    void updateFeeStatus_ShouldThrowAccessDenied_WhenRequestingUserIsNotOwnerAndHasNoWriteAllPrivilege() {
        authenticateAs("john", "ROLE_FINANCE");
        Fee existingFee = Fee.builder().id(1).idUser(7).build();
        when(feeService.findFeeById(1, false)).thenReturn(existingFee);
        when(userFacade.findUserByUsername("john")).thenReturn(AppUser.builder().id(99L).build());

        assertThatThrownBy(() -> feeFacade.updateFeeStatus(1, PaymentStatus.PAID))
                .isInstanceOf(AccessDeniedException.class);

        verify(feeService, never()).updateFee(any());
    }

    @Test
    @DisplayName("updateFeeStatus should update the status of another user's fee when the user has the WRITE_ALL authority")
    void updateFeeStatus_ShouldUpdateStatus_WhenUserHasWriteAllAuthority() {
        authenticateAs("admin", "FINANCE_FEE_WRITE_ALL");
        Fee existingFee = Fee.builder().id(1).idUser(7).feeStatus(PaymentStatus.TO_PAY).build();
        when(feeService.findFeeById(1, false)).thenReturn(existingFee);
        Fee updatedFee = Fee.builder().id(1).idUser(7).feeStatus(PaymentStatus.PAID).build();
        when(feeService.findFeeById(1, true)).thenReturn(updatedFee);

        Fee result = feeFacade.updateFeeStatus(1, PaymentStatus.PAID);

        assertThat(result.getFeeStatus()).isEqualTo(PaymentStatus.PAID);
        verify(userFacade, never()).findUserByUsername(any());
    }

    // ---- deleteFeeById / deleteFeeInstallmentById (DELETE) ----

    @Test
    @DisplayName("deleteFeeById should throw access denied when the requesting user is not the owner and lacks DELETE_ALL")
    void deleteFeeById_ShouldThrowAccessDenied_WhenRequestingUserIsNotOwnerAndHasNoDeleteAllPrivilege() {
        authenticateAs("john", "ROLE_FINANCE");
        when(feeService.findFeeById(99, false)).thenReturn(Fee.builder().id(99).idUser(7).build());
        when(userFacade.findUserByUsername("john")).thenReturn(AppUser.builder().id(99L).build());

        assertThatThrownBy(() -> feeFacade.deleteFeeById(99))
                .isInstanceOf(AccessDeniedException.class);

        verify(feeService, never()).deleteFee(anyInt());
    }

    @Test
    @DisplayName("deleteFeeById should throw access denied when the user has only the WRITE_ALL authority, not DELETE_ALL")
    void deleteFeeById_ShouldThrowAccessDenied_WhenUserHasOnlyWriteAllAuthority() {
        authenticateAs("john", "FINANCE_FEE_WRITE_ALL");
        when(feeService.findFeeById(99, false)).thenReturn(Fee.builder().id(99).idUser(7).build());
        when(userFacade.findUserByUsername("john")).thenReturn(AppUser.builder().id(99L).build());

        assertThatThrownBy(() -> feeFacade.deleteFeeById(99))
                .isInstanceOf(AccessDeniedException.class);

        verify(feeService, never()).deleteFee(anyInt());
    }

    @Test
    @DisplayName("deleteFeeById should delete the fee when the requesting user is its owner")
    void deleteFeeById_ShouldDeleteOwnFee_WhenRequestingUserIsOwner() {
        authenticateAs("john", "ROLE_FINANCE");
        when(feeService.findFeeById(99, false)).thenReturn(Fee.builder().id(99).idUser(7).build());
        when(userFacade.findUserByUsername("john")).thenReturn(AppUser.builder().id(7L).build());

        feeFacade.deleteFeeById(99);

        verify(feeService).deleteFee(99);
    }

    @Test
    @DisplayName("deleteFeeById should delete any fee, even someone else's, when the user has the DELETE_ALL authority")
    void deleteFeeById_ShouldDeleteAnyFee_WhenUserHasDeleteAllAuthority() {
        authenticateAs("admin", "FINANCE_FEE_DELETE_ALL");
        when(feeService.findFeeById(99, false)).thenReturn(Fee.builder().id(99).idUser(7).build());

        feeFacade.deleteFeeById(99);

        verify(feeService).deleteFee(99);
        verify(userFacade, never()).findUserByUsername(any());
    }

    @Test
    @DisplayName("deleteFeeInstallmentById should throw access denied when the requesting user does not own the parent fee and lacks DELETE_ALL")
    void deleteFeeInstallmentById_ShouldThrowAccessDenied_WhenRequestingUserIsNotOwnerAndHasNoDeleteAllPrivilege() {
        authenticateAs("john", "ROLE_FINANCE");
        FeeInstallment installment = FeeInstallment.builder().idFeeInstallment(5).idFee(99).build();
        when(feeService.getFeeInstallment(5)).thenReturn(installment);
        when(feeService.findFeeById(99, false)).thenReturn(Fee.builder().id(99).idUser(7).build());
        when(userFacade.findUserByUsername("john")).thenReturn(AppUser.builder().id(99L).build());

        assertThatThrownBy(() -> feeFacade.deleteFeeInstallmentById(5))
                .isInstanceOf(AccessDeniedException.class);

        verify(feeService, never()).deleteFeeInstallment(anyInt());
    }

    @Test
    @DisplayName("deleteFeeInstallmentById should delete the installment when the user has the DELETE_ALL authority")
    void deleteFeeInstallmentById_ShouldDelete_WhenUserHasDeleteAllAuthority() {
        authenticateAs("admin", "FINANCE_FEE_DELETE_ALL");
        FeeInstallment installment = FeeInstallment.builder().idFeeInstallment(5).idFee(99).build();
        when(feeService.getFeeInstallment(5)).thenReturn(installment);
        when(feeService.findFeeById(99, false)).thenReturn(Fee.builder().id(99).idUser(7).build());

        feeFacade.deleteFeeInstallmentById(5);

        verify(feeService).deleteFeeInstallment(5);
        verify(userFacade, never()).findUserByUsername(any());
    }

    // ---- Rata oplaty zaplacona karta kredytowa (bez podwojnego liczenia wydatku) ----

    private FeeInstallment feeInstallment(PaymentStatus status) {
        return FeeInstallment.builder()
                .idFeeInstallment(5)
                .idFee(99)
                .installmentAmountToPay(Money.of(120, "PLN"))
                .installmentAmountPaid(Money.of(120, "PLN"))
                .paymentDate(status == PaymentStatus.PAID ? LocalDate.of(2026, 11, 10) : null)
                .paymentStatus(status)
                .build();
    }

    private Fee fee() {
        return Fee.builder().id(99).idUser(7).name("Internet").firm(Firm.builder().id(12).build()).build();
    }

    @Test
    @DisplayName("updateFeeInstallment paid with a card should create a linked card purchase instead of a transaction")
    void updateFeeInstallment_ShouldCreateCardPurchaseAndNoTransaction_WhenPaidWithCard() {
        when(feeService.getFeeInstallment(5)).thenReturn(feeInstallment(PaymentStatus.TO_PAY));
        when(feeService.findFeeById(99, false)).thenReturn(fee());
        when(addPurchaseUseCase.addPurchase(any())).thenAnswer(invocation -> invocation.getArgument(0));

        feeFacade.updateFeeInstallment(feeInstallment(PaymentStatus.PAID), 3);

        ArgumentCaptor<Purchase> captor = ArgumentCaptor.forClass(Purchase.class);
        verify(addPurchaseUseCase).addPurchase(captor.capture());
        Purchase purchase = captor.getValue();
        assertThat(purchase.getIdCard()).isEqualTo(3);
        assertThat(purchase.getIdUser()).isEqualTo(7);
        assertThat(purchase.getIdFirm()).isEqualTo(12);
        assertThat(purchase.getIdFeeInstallment()).isEqualTo(5);
        assertThat(purchase.getIdLoanInstallment()).isNull();
        assertThat(purchase.getAmount()).isEqualByComparingTo(new BigDecimal("120"));
        assertThat(purchase.getPurchaseDate()).isEqualTo(LocalDate.of(2026, 11, 10));
        assertThat(purchase.getPaymentStatus()).isEqualTo(PaymentStatus.TO_PAY);
        assertThat(purchase.getName()).isEqualTo("Opłata za Internet");
        verify(bankTransactionRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateFeeInstallment paid from the account should save a transaction and no card purchase")
    void updateFeeInstallment_ShouldSaveTransaction_WhenPaidWithoutCard() {
        when(feeService.getFeeInstallment(5)).thenReturn(feeInstallment(PaymentStatus.TO_PAY));
        Fee fee = fee();
        when(feeService.findFeeById(99, false)).thenReturn(fee);
        when(apiFeeMapper.toBankTransaction(any(), eq(fee), anyInt())).thenReturn(BankTransactionDbDto.builder().build());

        feeFacade.updateFeeInstallment(feeInstallment(PaymentStatus.PAID), null);

        verify(bankTransactionRepository).save(any());
        verify(addPurchaseUseCase, never()).addPurchase(any());
    }

    @Test
    @DisplayName("updateFeeInstallment marked PAID without a payment date should be rejected before anything is saved")
    void updateFeeInstallment_ShouldThrow_WhenPaidWithoutPaymentDate() {
        FeeInstallment paidWithoutDate = FeeInstallment.builder()
                .idFeeInstallment(5)
                .idFee(99)
                .installmentAmountPaid(Money.of(120, "PLN"))
                .paymentStatus(PaymentStatus.PAID)
                .build();

        assertThatThrownBy(() -> feeFacade.updateFeeInstallment(paidWithoutDate, 3))
                .isInstanceOf(FeeNotValidException.class);

        verify(feeService, never()).updateFeeInstallment(any());
        verify(addPurchaseUseCase, never()).addPurchase(any());
        verify(bankTransactionRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateFeeInstallment reverted to unpaid should delete its not yet repaid card purchase")
    void updateFeeInstallment_ShouldDeleteUnpaidCardPurchase_WhenRevertedToUnpaid() {
        when(feeService.getFeeInstallment(5)).thenReturn(feeInstallment(PaymentStatus.PAID));
        when(getPurchaseUseCase.findByFeeInstallment(5)).thenReturn(Optional.of(
                Purchase.builder().id(42).idFeeInstallment(5).paymentStatus(PaymentStatus.TO_PAY).build()));

        feeFacade.updateFeeInstallment(feeInstallment(PaymentStatus.TO_PAY), null);

        verify(feeService).updateFeeInstallment(any());
        verify(deletePurchaseUseCase).deletePurchase(42);
        verify(bankTransactionRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateFeeInstallment reverted to unpaid should be rejected when its card purchase is already repaid")
    void updateFeeInstallment_ShouldThrow_WhenRevertedAndCardPurchaseAlreadyRepaid() {
        when(feeService.getFeeInstallment(5)).thenReturn(feeInstallment(PaymentStatus.PAID));
        when(getPurchaseUseCase.findByFeeInstallment(5)).thenReturn(Optional.of(
                Purchase.builder().id(42).idFeeInstallment(5).paymentStatus(PaymentStatus.PAID).build()));

        assertThatThrownBy(() -> feeFacade.updateFeeInstallment(feeInstallment(PaymentStatus.TO_PAY), null))
                .isInstanceOf(InstallmentCardPurchaseAlreadyPaidException.class);

        verify(feeService, never()).updateFeeInstallment(any());
        verify(deletePurchaseUseCase, never()).deletePurchase(anyInt());
    }
}
