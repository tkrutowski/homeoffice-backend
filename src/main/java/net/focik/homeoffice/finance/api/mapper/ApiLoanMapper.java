package net.focik.homeoffice.finance.api.mapper;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.finance.api.dto.LoanDto;
import net.focik.homeoffice.finance.api.dto.LoanFromPurchasesDraftDto;
import net.focik.homeoffice.finance.api.dto.LoanInstallmentDto;
import net.focik.homeoffice.finance.api.dto.ParsedLoanScheduleDto;
import net.focik.homeoffice.finance.domain.loan.schedule.ParsedLoanSchedule;
import net.focik.homeoffice.finance.domain.exception.LoanNotValidException;
import net.focik.homeoffice.finance.domain.loan.Loan;
import net.focik.homeoffice.finance.domain.loan.LoanFromPurchasesDraft;
import net.focik.homeoffice.finance.domain.loan.LoanInstallment;
import net.focik.homeoffice.finance.domain.transaction.model.TransactionType;
import net.focik.homeoffice.finance.infrastructure.dto.BankTransactionDbDto;
import net.focik.homeoffice.utils.UserHelper;
import net.focik.homeoffice.utils.share.PaymentStatus;
import org.javamoney.moneta.Money;
import org.springframework.stereotype.Component;

import javax.money.CurrencyUnit;
import javax.money.Monetary;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ApiLoanMapper {

    private final ApiBankMapper bankMapper;
    private final ApiPurchaseMapper purchaseMapper;

    public Loan toDomain(LoanDto dto) {
        valid(dto);
        return Loan.builder()
                .id(dto.getId())
                .bank(bankMapper.toDomain(dto.getBank()))
                .idUser(dto.getIdUser())
                .name(dto.getName())
                .amount(Money.of(BigDecimal.valueOf(dto.getAmount().doubleValue()), "PLN"))
                .date(dto.getDate())
                .loanNumber(dto.getLoanNumber())
                .accountNumber(dto.getAccountNumber())
                .firstPaymentDate(dto.getFirstPaymentDate())
                .numberOfInstallments(dto.getNumberOfInstallments())
                .installmentAmount(Money.of(BigDecimal.valueOf(dto.getInstallmentAmount().doubleValue()), "PLN"))
                .loanStatus(dto.getLoanStatus())
                .otherInfo(dto.getOtherInfo())
                .loanCost(Money.of(BigDecimal.valueOf(dto.getLoanCost().doubleValue()), "PLN"))
                .commissionFinanced(dto.isCommissionFinanced())
                .interestRate(toBigDecimal(dto.getInterestRate()))
                .interestRateType(dto.getInterestRateType())
                .rrso(toBigDecimal(dto.getRrso()))
                .disbursementDate(dto.getDisbursementDate())
                .insuranceCost(toMoney(dto.getInsuranceCost()))
                .scheduleSource(dto.getScheduleSource())
                .installments(dto.getInstallmentList() != null
                        ? dto.getInstallmentList().stream().map(this::toScheduleRow).collect(Collectors.toList())
                        : new ArrayList<>())
                .build();
    }

    /**
     * Wiersz harmonogramu z banku (nowy kredyt albo aktualizacja harmonogramu) - bez wymogu idLoan,
     * bo kredyt może jeszcze nie istnieć. Wpłaty ustawia backend, tu brane są tylko dane harmonogramu.
     */
    public LoanInstallment toScheduleRow(LoanInstallmentDto dto) {
        return LoanInstallment.builder()
                .idLoanInstallment(dto.getIdLoanInstallment())
                .idLoan(dto.getIdLoan())
                .installmentNumber(dto.getInstallmentNumber())
                .installmentAmountToPay(toMoney(dto.getInstallmentAmountToPay()))
                .installmentAmountPaid(toMoney(dto.getInstallmentAmountPaid()))
                .paymentDeadline(dto.getPaymentDeadline())
                .paymentDate(dto.getPaymentDate())
                .paymentStatus(dto.getPaymentStatus())
                .principalAmount(toMoney(dto.getPrincipalAmount()))
                .interestAmount(toMoney(dto.getInterestAmount()))
                .balanceAfter(toMoney(dto.getBalanceAfter()))
                .build();
    }

    private static BigDecimal toBigDecimal(Number value) {
        return value == null ? null : new BigDecimal(value.toString());
    }

    private static Money toMoney(Number value) {
        return value == null ? null : Money.of(new BigDecimal(value.toString()), "PLN");
    }

    private static Double toDouble(Money money) {
        return money == null ? null : money.getNumber().doubleValue();
    }

    public LoanDto toDto(Loan l) {
        return LoanDto.builder()
                .id(l.getId())
                .bank(bankMapper.toDto(l.getBank()))
                .idUser(l.getIdUser())
                .name(l.getName())
                .amount(l.getAmount().getNumber().doubleValue())
                .date(l.getDate())
                .loanNumber(l.getLoanNumber())
                .accountNumber(l.getAccountNumber())
                .firstPaymentDate(l.getFirstPaymentDate())
                .numberOfInstallments(l.getNumberOfInstallments())
                .installmentAmount(l.getInstallmentAmount().getNumber().doubleValue())
                .loanStatus(l.getLoanStatus())
                .loanCost(l.getLoanCost().getNumber().doubleValue())
                .commissionFinanced(l.isCommissionFinanced())
                .interestRate(l.getInterestRate())
                .interestRateType(l.getInterestRateType())
                .rrso(l.getRrso())
                .disbursementDate(l.getDisbursementDate())
                .insuranceCost(toDouble(l.getInsuranceCost()))
                .scheduleSource(l.getScheduleSource())
                .otherInfo(l.getOtherInfo() == null ? "" : l.getOtherInfo())
                .installmentList(l.getInstallments() != null ? l.getInstallments()
                        .stream().map(this::toDto).collect(Collectors.toList()) : new ArrayList<>())
                .amountToPay(getAmountToPay(l.getInstallments()))
                .build();
    }

    private String getAmountToPay(List<LoanInstallment> loanInstallments) {
        CurrencyUnit currencyUnit = Monetary.getCurrency("PLN");
        if (loanInstallments != null) {
            Money reduce = loanInstallments.stream()
//                    .filter(loanInstallment -> loanInstallment.getPaymentStatus() == PaymentStatus.TO_PAY)
                    .filter(loanInstallment -> PaymentStatus.TO_PAY.equals(loanInstallment.getPaymentStatus()))
                    .map(LoanInstallment::getInstallmentAmountToPay)
                    .reduce((money, money2) -> money2.add(money))
                    .orElse(Money.zero(currencyUnit));
            long count = loanInstallments.stream()
                    .filter(loanInstallment -> loanInstallment.getPaymentStatus() == PaymentStatus.TO_PAY)
                    .count();
            return String.format("%.2f (%d)", reduce.getNumber().doubleValue(), count);
        }
        return "??? (?)";
    }

    public LoanInstallmentDto toDto(LoanInstallment l) {
        return LoanInstallmentDto.builder()
                .idLoanInstallment(l.getIdLoanInstallment())
                .idLoan(l.getIdLoan())
                .installmentNumber(l.getInstallmentNumber())
                .installmentAmountToPay(l.getInstallmentAmountToPay().getNumber().doubleValue())
                .installmentAmountPaid(l.getInstallmentAmountPaid().getNumber().doubleValue())
                .paymentDeadline(l.getPaymentDeadline())
                .paymentDate(l.getPaymentDate())
                .paymentStatus(l.getPaymentStatus())
                .principalAmount(toDouble(l.getPrincipalAmount()))
                .interestAmount(toDouble(l.getInterestAmount()))
                .balanceAfter(toDouble(l.getBalanceAfter()))
                .build();
    }

    public LoanInstallment toDomain(LoanInstallmentDto dto) {
        valid(dto);
        return LoanInstallment.builder()
                .idLoanInstallment(dto.getIdLoanInstallment())
                .idLoan(dto.getIdLoan())
                .installmentNumber(dto.getInstallmentNumber())
                .installmentAmountToPay(Money.of(BigDecimal.valueOf(dto.getInstallmentAmountToPay().doubleValue()), "PLN"))
                .installmentAmountPaid(Money.of(BigDecimal.valueOf(dto.getInstallmentAmountPaid().doubleValue()), "PLN"))
                .paymentDeadline(dto.getPaymentDeadline())
                .paymentDate(dto.getPaymentDate())
                .paymentStatus(dto.getPaymentStatus())
                .build();
    }

    private void valid(LoanDto dto) {
        if (dto.getIdUser() == 0)
            throw new LoanNotValidException("IdUser can't be null.");
    }

    private void valid(LoanInstallmentDto dto) {
        if (dto.getIdLoan() == 0)
            throw new LoanNotValidException("IdLoan can't be null.");
    }

    public ParsedLoanScheduleDto toDto(ParsedLoanSchedule parsed) {
        return ParsedLoanScheduleDto.builder()
                .installmentList(parsed.installments().stream().map(this::toDto).collect(Collectors.toList()))
                .loanAmount(parsed.loanAmount())
                .interestRate(parsed.interestRate())
                .interestRateType(parsed.interestRateType())
                .rrso(parsed.rrso())
                .disbursementDate(parsed.disbursementDate())
                .balanceBeforePayment(parsed.balanceBeforePayment())
                .warnings(parsed.warnings())
                .notes(parsed.notes())
                .build();
    }

    public LoanFromPurchasesDraftDto toDto(LoanFromPurchasesDraft draft) {
        return LoanFromPurchasesDraftDto.builder()
                .suggestedAmount(draft.getSuggestedAmount() != null
                        ? String.format("%.2f", draft.getSuggestedAmount()).replace(",", ".")
                        : null)
                .suggestedName(draft.getSuggestedName())
                .suggestedDate(draft.getSuggestedDate())
                .purchases(draft.getPurchases() != null
                        ? draft.getPurchases().stream().map(purchaseMapper::toDto).collect(Collectors.toList())
                        : new ArrayList<>())
                .warnings(draft.getWarnings())
                .build();
    }

    public BankTransactionDbDto toBankTransaction(LoanInstallment installment, Loan loan, int transactionCategoryId, int firmId) {
        return BankTransactionDbDto.builder()
                .idFirm(firmId)
                .idUser(UserHelper.getCurrentUserId())
                .description(String.format("%s: rata nr %d", loan.getName(), installment.getInstallmentNumber()))
                .transactionDate(installment.getPaymentDate())
                .amount(installment.getInstallmentAmountPaid().getNumberStripped())
                .transactionType(TransactionType.LOAN_PAYMENT)
                .transactionCategoryId(transactionCategoryId)
                .purchaseId(null)
                .boughtOnCredit(false)
                .build();
    }
}