package net.focik.homeoffice.finance.domain.loan;

import net.focik.homeoffice.finance.domain.exception.LoanNotValidException;
import net.focik.homeoffice.finance.domain.loan.port.secondary.LoanRepository;
import net.focik.homeoffice.utils.share.PaymentStatus;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Harmonogram z banku: zapis nowego kredytu, podmiana harmonogramu, wpłata nie gubi rozbicia raty. */
@ExtendWith(MockitoExtension.class)
class LoanServiceScheduleTest {

    @Mock
    private LoanRepository loanRepository;

    private LoanService loanService;

    @BeforeEach
    void setUp() {
        loanService = new LoanService(loanRepository);
    }

    private static Money pln(double value) {
        return Money.of(value, "PLN");
    }

    private static LoanInstallment row(int number, String deadline, double amount, double principal, double interest, double balance) {
        return LoanInstallment.builder()
                .installmentNumber(number)
                .paymentDeadline(LocalDate.parse(deadline))
                .installmentAmountToPay(pln(amount))
                .principalAmount(pln(principal))
                .interestAmount(pln(interest))
                .balanceAfter(pln(balance))
                .build();
    }

    private static Loan newLoan(List<LoanInstallment> installments) {
        return Loan.builder()
                .idUser(1)
                .name("Wykup")
                .amount(pln(2000))
                .date(LocalDate.of(2026, 11, 11))
                .installmentAmount(pln(0))
                .numberOfInstallments(0)
                .loanCost(pln(0))
                .loanStatus(PaymentStatus.TO_PAY)
                .installments(new ArrayList<>(installments))
                .build();
    }

    @Test
    @DisplayName("saveLoan with a bank schedule saves its rows and derives count, first date and installment amount")
    @SuppressWarnings("unchecked")
    void saveLoan_ShouldUseBankSchedule_WhenInstallmentsGiven() {
        when(loanRepository.saveLoan(any())).thenAnswer(inv -> {
            Loan loan = inv.getArgument(0);
            loan.setId(42);
            return loan;
        });
        when(loanRepository.saveLoanInstallment(anyList())).thenAnswer(inv -> inv.getArgument(0));

        // celowo nie po kolei - serwis sortuje po numerze
        Loan saved = loanService.saveLoan(newLoan(List.of(
                row(2, "2027-01-15", 1020.34, 1008.48, 11.86, 0),
                row(1, "2026-12-15", 1000.00, 991.52, 8.48, 1008.48))));

        assertThat(saved.getScheduleSource()).isEqualTo(ScheduleSource.BANK);
        assertThat(saved.getNumberOfInstallments()).isEqualTo(2);
        assertThat(saved.getFirstPaymentDate()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(saved.getInstallmentAmount()).isEqualTo(pln(1000));

        ArgumentCaptor<List<LoanInstallment>> captor = ArgumentCaptor.forClass(List.class);
        verify(loanRepository).saveLoanInstallment(captor.capture());
        List<LoanInstallment> installments = captor.getValue();
        assertThat(installments).extracting(LoanInstallment::getInstallmentNumber).containsExactly(1, 2);
        assertThat(installments).allSatisfy(i -> {
            assertThat(i.getIdLoan()).isEqualTo(42);
            assertThat(i.getPaymentStatus()).isEqualTo(PaymentStatus.TO_PAY);
            assertThat(i.getInstallmentAmountPaid()).isEqualTo(pln(0));
        });
        assertThat(installments.get(1).getInstallmentAmountToPay()).isEqualTo(pln(1020.34));
        assertThat(installments.get(1).getPrincipalAmount()).isEqualTo(pln(1008.48));
        assertThat(installments.get(1).getBalanceAfter()).isEqualTo(pln(0));
    }

    @Test
    @DisplayName("saveLoan without installments keeps calculating equal installments")
    @SuppressWarnings("unchecked")
    void saveLoan_ShouldCalculateEqualInstallments_WhenNoSchedule() {
        Loan loan = newLoan(List.of());
        loan.setInstallmentAmount(pln(500));
        loan.setNumberOfInstallments(3);
        loan.setFirstPaymentDate(LocalDate.of(2026, 12, 15));
        when(loanRepository.saveLoan(any())).thenAnswer(inv -> inv.getArgument(0));
        when(loanRepository.saveLoanInstallment(anyList())).thenAnswer(inv -> inv.getArgument(0));

        Loan saved = loanService.saveLoan(loan);

        assertThat(saved.getScheduleSource()).isEqualTo(ScheduleSource.CALCULATED);
        ArgumentCaptor<List<LoanInstallment>> captor = ArgumentCaptor.forClass(List.class);
        verify(loanRepository).saveLoanInstallment(captor.capture());
        assertThat(captor.getValue()).hasSize(3)
                .allSatisfy(i -> assertThat(i.getInstallmentAmountToPay()).isEqualTo(pln(500)));
        assertThat(captor.getValue().get(2).getPaymentDeadline()).isEqualTo(LocalDate.of(2027, 2, 15));
    }

    @Test
    @DisplayName("saveLoan rejects an interest rate above 100 %")
    void saveLoan_ShouldReject_WhenInterestRateAbove100() {
        Loan loan = newLoan(List.of(row(1, "2026-12-15", 1000, 990, 10, 0)));
        loan.setInterestRate(new java.math.BigDecimal("100.5"));

        assertThatThrownBy(() -> loanService.saveLoan(loan))
                .isInstanceOf(LoanNotValidException.class)
                .hasMessageContaining("100 %");
        verify(loanRepository, never()).saveLoan(any());
    }

    @Test
    @DisplayName("saveLoan rejects a schedule with a gap in installment numbers")
    void saveLoan_ShouldReject_WhenScheduleHasGap() {
        Loan loan = newLoan(List.of(
                row(1, "2026-12-15", 1000, 990, 10, 1010),
                row(3, "2027-02-15", 1000, 1000, 10, 0)));

        assertThatThrownBy(() -> loanService.saveLoan(loan)).isInstanceOf(LoanNotValidException.class);
        verify(loanRepository, never()).saveLoan(any());
    }

    private static LoanInstallment existing(int id, int number, PaymentStatus status, double paid) {
        return LoanInstallment.builder()
                .idLoanInstallment(id)
                .idLoan(7)
                .installmentNumber(number)
                .installmentAmountToPay(pln(467.69))
                .installmentAmountPaid(pln(paid))
                .paymentDeadline(LocalDate.of(2026, number, 15))
                .paymentDate(status == PaymentStatus.PAID ? LocalDate.of(2026, number, 14) : null)
                .paymentStatus(status)
                .build();
    }

    @Test
    @DisplayName("replaceSchedule keeps payments, updates schedule data, adds new and removes unpaid extra installments")
    @SuppressWarnings("unchecked")
    void replaceSchedule_ShouldKeepPaymentsAndMatchByNumber() {
        Loan loan = Loan.builder().id(7).idUser(1).scheduleSource(ScheduleSource.CALCULATED).build();
        when(loanRepository.findLoanById(7)).thenReturn(Optional.of(loan));
        when(loanRepository.findLoanInstallmentByLoanId(7)).thenReturn(List.of(
                existing(101, 1, PaymentStatus.PAID, 470),
                existing(102, 2, PaymentStatus.TO_PAY, 0),
                existing(103, 3, PaymentStatus.TO_PAY, 0)));

        loanService.replaceSchedule(7, List.of(
                row(1, "2026-01-15", 467.69, 94.43, 373.26, 900),
                row(2, "2026-02-15", 452.16, 359.45, 92.71, 450)));

        ArgumentCaptor<List<LoanInstallment>> captor = ArgumentCaptor.forClass(List.class);
        verify(loanRepository).saveLoanInstallment(captor.capture());
        List<LoanInstallment> saved = captor.getValue();
        assertThat(saved).hasSize(2);

        LoanInstallment first = saved.get(0);
        assertThat(first.getIdLoanInstallment()).isEqualTo(101);
        assertThat(first.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(first.getInstallmentAmountPaid()).isEqualTo(pln(470));
        assertThat(first.getPaymentDate()).isEqualTo(LocalDate.of(2026, 1, 14));
        assertThat(first.getPrincipalAmount()).isEqualTo(pln(94.43));

        LoanInstallment second = saved.get(1);
        assertThat(second.getIdLoanInstallment()).isEqualTo(102);
        assertThat(second.getInstallmentAmountToPay()).isEqualTo(pln(452.16));
        assertThat(second.getBalanceAfter()).isEqualTo(pln(450));

        verify(loanRepository).deleteLoanInstallmentById(103);
        assertThat(loan.getScheduleSource()).isEqualTo(ScheduleSource.BANK);
        assertThat(loan.getNumberOfInstallments()).isEqualTo(2);
        // kwota raty = najbliższa niezapłacona
        assertThat(loan.getInstallmentAmount()).isEqualTo(pln(452.16));
        verify(loanRepository).saveLoan(loan);
    }

    @Test
    @DisplayName("replaceSchedule rejects a schedule that drops a paid installment")
    void replaceSchedule_ShouldReject_WhenPaidInstallmentMissing() {
        when(loanRepository.findLoanById(7)).thenReturn(Optional.of(Loan.builder().id(7).build()));
        when(loanRepository.findLoanInstallmentByLoanId(7)).thenReturn(List.of(
                existing(101, 1, PaymentStatus.PAID, 470),
                existing(102, 2, PaymentStatus.PAID, 470)));

        assertThatThrownBy(() -> loanService.replaceSchedule(7, List.of(row(1, "2026-01-15", 467.69, 94.43, 373.26, 0))))
                .isInstanceOf(LoanNotValidException.class)
                .hasMessageContaining("nr 2");
        verify(loanRepository, never()).saveLoanInstallment(anyList());
        verify(loanRepository, never()).deleteLoanInstallmentById(anyInt());
    }

    @Test
    @DisplayName("updateLoanInstallment keeps principal, interest and balance from the database")
    void updateLoanInstallment_ShouldKeepScheduleSplit() {
        LoanInstallment inDb = row(1, "2026-12-15", 964.28, 599.72, 364.56, 27678.45).toBuilder()
                .idLoanInstallment(5).idLoan(7).build();
        when(loanRepository.findLoanInstallmentById(5)).thenReturn(Optional.of(inDb));
        when(loanRepository.saveLoanInstallment(any(LoanInstallment.class))).thenAnswer(inv -> inv.getArgument(0));

        // wpłata z frontendu bez pól harmonogramu
        LoanInstallment payment = LoanInstallment.builder()
                .idLoanInstallment(5).idLoan(7).installmentNumber(1)
                .installmentAmountToPay(pln(964.28)).installmentAmountPaid(pln(964.28))
                .paymentDeadline(LocalDate.of(2026, 12, 15)).paymentDate(LocalDate.of(2026, 12, 14))
                .paymentStatus(PaymentStatus.PAID)
                .build();

        LoanInstallment saved = loanService.updateLoanInstallment(payment);

        assertThat(saved.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(saved.getPrincipalAmount()).isEqualTo(pln(599.72));
        assertThat(saved.getInterestAmount()).isEqualTo(pln(364.56));
        assertThat(saved.getBalanceAfter()).isEqualTo(pln(27678.45));
    }
}
