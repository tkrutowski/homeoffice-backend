package net.focik.homeoffice.finance.domain.loan;

import lombok.AllArgsConstructor;
import net.focik.homeoffice.finance.domain.exception.LoanInstallmentNotFoundException;
import net.focik.homeoffice.finance.domain.exception.LoanNotFoundException;
import net.focik.homeoffice.finance.domain.exception.LoanNotValidException;
import net.focik.homeoffice.finance.domain.loan.port.secondary.LoanRepository;
import net.focik.homeoffice.utils.share.PaymentStatus;
import org.javamoney.moneta.Money;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
class LoanService {

    private static final Money ZERO = Money.of(0, "PLN");

    private final LoanRepository loanRepository;

    //-----------------------------LOAN---------------------------


    /**
     * Zapis nowego kredytu z ratami. Gdy kredyt przychodzi z listą rat (harmonogram z banku), raty są
     * zapisywane z tej listy, a liczba rat, pierwsza rata i kwota raty wynikają z harmonogramu.
     * Bez listy - równe raty wyliczone z liczby i kwoty raty (jak dotąd).
     */
    @Transactional
    public Loan saveLoan(Loan loan) {
        validateInterestRate(loan);
        List<LoanInstallment> bankSchedule = loan.getInstallments() == null || loan.getInstallments().isEmpty()
                ? List.of()
                : validatedSchedule(loan.getInstallments());
        boolean fromBank = !bankSchedule.isEmpty();
        if (fromBank) {
            loan.setScheduleSource(ScheduleSource.BANK);
            applyScheduleSummary(loan, bankSchedule);
        } else {
            loan.setScheduleSource(ScheduleSource.CALCULATED);
        }
        if (isNotValid(loan))
            throw new LoanNotValidException();

        Loan saved = loanRepository.saveLoan(loan);
        List<LoanInstallment> loanInstallments = new ArrayList<>();
        if (fromBank) {
            for (LoanInstallment row : bankSchedule) {
                loanInstallments.add(row.toBuilder()
                        .idLoanInstallment(0)
                        .idLoan(saved.getId())
                        .installmentAmountPaid(ZERO)
                        .paymentDate(null)
                        .paymentStatus(PaymentStatus.TO_PAY)
                        .build());
            }
        } else {
            for (int i = 0; i < saved.getNumberOfInstallments(); i++) {
                loanInstallments.add(LoanInstallment.builder()
                        .idLoan(saved.getId())
                        .installmentNumber(i + 1)
                        .installmentAmountToPay(loan.getInstallmentAmount())
                        .installmentAmountPaid(ZERO)
                        .paymentDeadline(loan.getFirstPaymentDate().plusMonths(i))
                        .paymentStatus(PaymentStatus.TO_PAY)
                        .build());
            }
        }
        List<LoanInstallment> savedLoanInstallments = addLoanInstallment(loanInstallments);
        saved.setInstallments(savedLoanInstallments);
        return saved;
    }

    /**
     * Zastępuje harmonogram kredytu harmonogramem z banku (np. po zmianie oprocentowania zmiennego).
     * Raty dopasowywane po numerze: kwota do zapłaty, termin i rozbicie raty pochodzą z nowego
     * harmonogramu, a wpłaty (kwota zapłacona, data, status) zostają. Raty spoza nowego harmonogramu
     * są usuwane - chyba że są zapłacone, wtedy cała zmiana jest odrzucana.
     */
    @Transactional
    public Loan replaceSchedule(int idLoan, List<LoanInstallment> schedule) {
        Loan loan = findLoanById(idLoan, false);
        if (schedule == null || schedule.isEmpty())
            throw new LoanNotValidException("Harmonogram nie zawiera rat.");
        List<LoanInstallment> rows = validatedSchedule(schedule);

        Map<Integer, LoanInstallment> existingByNumber = new HashMap<>();
        for (LoanInstallment existing : findLoanInstallmentByLoanId(idLoan)) {
            existingByNumber.putIfAbsent(existing.getInstallmentNumber(), existing);
        }
        Set<Integer> newNumbers = rows.stream().map(LoanInstallment::getInstallmentNumber).collect(Collectors.toSet());
        List<LoanInstallment> removed = existingByNumber.values().stream()
                .filter(existing -> !newNumbers.contains(existing.getInstallmentNumber()))
                .toList();
        for (LoanInstallment existing : removed) {
            if (isPaid(existing))
                throw new LoanNotValidException("Rata nr " + existing.getInstallmentNumber()
                        + " jest zapłacona, a nie ma jej w nowym harmonogramie.");
        }

        List<LoanInstallment> toSave = rows.stream()
                .map(row -> {
                    LoanInstallment existing = existingByNumber.get(row.getInstallmentNumber());
                    LoanInstallment.LoanInstallmentBuilder builder = existing != null
                            ? existing.toBuilder()
                            : LoanInstallment.builder()
                            .idLoan(idLoan)
                            .installmentNumber(row.getInstallmentNumber())
                            .installmentAmountPaid(ZERO)
                            .paymentStatus(PaymentStatus.TO_PAY);
                    return builder
                            .installmentAmountToPay(row.getInstallmentAmountToPay())
                            .paymentDeadline(row.getPaymentDeadline())
                            .principalAmount(row.getPrincipalAmount())
                            .interestAmount(row.getInterestAmount())
                            .balanceAfter(row.getBalanceAfter())
                            .build();
                })
                .toList();
        loanRepository.saveLoanInstallment(toSave);
        removed.forEach(existing -> loanRepository.deleteLoanInstallmentById(existing.getIdLoanInstallment()));

        loan.setScheduleSource(ScheduleSource.BANK);
        applyScheduleSummary(loan, toSave);
        loanRepository.saveLoan(loan);
        return findLoanById(idLoan, true);
    }

    /** Wiersze harmonogramu posortowane po numerze; numery 1..n bez luk, termin i kwota raty wymagane. */
    private List<LoanInstallment> validatedSchedule(List<LoanInstallment> schedule) {
        List<LoanInstallment> rows = schedule.stream()
                .sorted(Comparator.comparingInt(LoanInstallment::getInstallmentNumber))
                .toList();
        for (int i = 0; i < rows.size(); i++) {
            LoanInstallment row = rows.get(i);
            if (row.getInstallmentNumber() != i + 1)
                throw new LoanNotValidException("Numery rat w harmonogramie muszą iść kolejno od 1 (oczekiwano "
                        + (i + 1) + ", jest " + row.getInstallmentNumber() + ").");
            if (row.getPaymentDeadline() == null)
                throw new LoanNotValidException("Rata nr " + row.getInstallmentNumber() + " nie ma terminu płatności.");
            if (row.getInstallmentAmountToPay() == null || !row.getInstallmentAmountToPay().isPositive())
                throw new LoanNotValidException("Rata nr " + row.getInstallmentNumber() + " musi mieć kwotę większą od zera.");
        }
        return rows;
    }

    /**
     * Liczba rat, pierwsza rata i kwota raty z harmonogramu. Kwota raty = najbliższa niezapłacona rata
     * (przy zmiennym oprocentowaniu to aktualna rata), a gdy wszystkie zapłacone - ostatnia.
     */
    private void applyScheduleSummary(Loan loan, List<LoanInstallment> rows) {
        List<LoanInstallment> sorted = rows.stream()
                .sorted(Comparator.comparingInt(LoanInstallment::getInstallmentNumber))
                .toList();
        loan.setNumberOfInstallments(sorted.size());
        loan.setFirstPaymentDate(sorted.get(0).getPaymentDeadline());
        loan.setInstallmentAmount(sorted.stream()
                .filter(row -> !isPaid(row))
                .findFirst()
                .orElse(sorted.get(sorted.size() - 1))
                .getInstallmentAmountToPay());
    }

    private static boolean isPaid(LoanInstallment installment) {
        return installment.getPaymentStatus() == PaymentStatus.PAID
                || (installment.getInstallmentAmountPaid() != null && installment.getInstallmentAmountPaid().isPositive());
    }

    public LoanInstallment addLoanInstallment(LoanInstallment loanInstallment) {
        return loanRepository.saveLoanInstallment(loanInstallment);
    }

    public List<LoanInstallment> addLoanInstallment(List<LoanInstallment> loanInstallment) {
        return loanRepository.saveLoanInstallment(loanInstallment);
    }

    Money getInstallmentLoansSumByStatus(int idLoan, PaymentStatus status) {
        Money sum = Money.of(0, "PLN");
        List<LoanInstallment> installments = loanRepository.findLoanInstallmentByLoanId(idLoan);

        if (status != null && status != PaymentStatus.ALL) {
            installments = installments.stream()
                    .filter(loanInstallment -> status.equals(loanInstallment.getPaymentStatus()))
                    .toList();
        }

        if (installments != null && !installments.isEmpty()) {
            for (LoanInstallment installment : installments) {
                sum = sum.add(installment.getInstallmentAmountToPay());
            }
        }
        return sum;
    }

    List<Loan> findLoansByUser(int idUser, PaymentStatus loanStatus, boolean withLoanInstallment) {
        List<Loan> loanByUserId = loanRepository.findLoanByUserId(idUser);

        if (withLoanInstallment) {
            for (Loan l : loanByUserId) {
                List<LoanInstallment> loanInstallmentList = findLoanInstallmentByLoanId(l.getId());
                l.addLoanInstallment(loanInstallmentList);
            }
        }

        if (loanStatus == null || loanStatus.equals(PaymentStatus.ALL))
            return loanByUserId;

        loanByUserId = loanByUserId.stream()
                .filter(loan -> loan.getLoanStatus().equals(loanStatus))
                .collect(Collectors.toList());


        return loanByUserId;
    }

    List<LoanInstallment> findLoanInstallmentByLoanId(int idLoan) {
        return loanRepository.findLoanInstallmentByLoanId(idLoan);
    }

    Loan findLoanById(int idLoan, boolean withLoanInstallment) {
        Optional<Loan> loanById = loanRepository.findLoanById(idLoan);

        if (loanById.isEmpty()) {
            throw new LoanNotFoundException(idLoan);
        }

        if (withLoanInstallment) {
            List<LoanInstallment> loanInstallmentList = findLoanInstallmentByLoanId(loanById.get().getId());
            loanById.get().addLoanInstallment(loanInstallmentList);
        }

        return loanById.get();
    }

    List<Loan> findLoansByStatus(PaymentStatus loanStatus, boolean withInstallment) {
        List<Loan> loans;
        if (loanStatus == null || PaymentStatus.ALL.equals(loanStatus)) {
            loans = loanRepository.findAll();
        } else {
            loans = loanRepository.findLoanByStatus(loanStatus);
        }

        if (withInstallment) {
            for (Loan l : loans) {
                List<LoanInstallment> loanInstallmentList = findLoanInstallmentByLoanId(l.getId());
                l.addLoanInstallment(loanInstallmentList);
            }
        }

        return loans;
    }

    @Transactional
    public void deleteLoan(int idLoan) {
        loanRepository.deleteLoanInstallmentByIdLoan(idLoan);
        loanRepository.deleteLoanById(idLoan);
    }

    public void updateLoan(Loan loan) {
        validateInterestRate(loan);
        if (isNotValid(loan))
            throw new LoanNotValidException();
        loanRepository.saveLoan(loan);
    }

    /**
     * Zapis raty (wpłata, zmiana statusu). Rozbicie raty i saldo pochodzą z harmonogramu, więc są
     * zawsze brane z bazy - zmienia je tylko {@link #replaceSchedule}, nie edycja wpłaty.
     */
    public LoanInstallment updateLoanInstallment(LoanInstallment loanInstallment) {
        LoanInstallment toSave = loanRepository.findLoanInstallmentById(loanInstallment.getIdLoanInstallment())
                .map(existing -> loanInstallment.toBuilder()
                        .principalAmount(existing.getPrincipalAmount())
                        .interestAmount(existing.getInterestAmount())
                        .balanceAfter(existing.getBalanceAfter())
                        .build())
                .orElse(loanInstallment);
        return loanRepository.saveLoanInstallment(toSave);
    }

    public void deleteLoanInstallment(int id) {
        loanRepository.deleteLoanInstallmentById(id);
    }

    /** Oprocentowanie nominalne 0-100 % (RRSO bez górnego limitu - chwilówki potrafią mieć setki procent). */
    private static final BigDecimal MAX_INTEREST_RATE = BigDecimal.valueOf(100);

    private static void validateInterestRate(Loan loan) {
        BigDecimal rate = loan.getInterestRate();
        if (rate != null && (rate.signum() < 0 || rate.compareTo(MAX_INTEREST_RATE) > 0))
            throw new LoanNotValidException("Oprocentowanie musi być między 0 a 100 %.");
    }

    private boolean isNotValid(Loan a) {
        if (Objects.equals(a.getAmount().getNumberStripped(), BigDecimal.ZERO))
            return true;
        if (Objects.equals(a.getInstallmentAmount().getNumberStripped(), BigDecimal.ZERO))
            return true;
        return a.getDate() == null;
    }

    private boolean isNotValid(LoanInstallment loanInstallment) {
        if (Objects.equals(loanInstallment.getInstallmentAmountPaid().getNumberStripped(), BigDecimal.ZERO))
            return true;
        return loanInstallment.getPaymentDate() == null;
    }


    public LoanInstallment getLoanInstallment(int idLoanInstallment) {
        Optional<LoanInstallment> loanInstallmentById = loanRepository.findLoanInstallmentById(idLoanInstallment);

        if (loanInstallmentById.isEmpty()) {
            throw new LoanInstallmentNotFoundException(idLoanInstallment);
        }
        return loanInstallmentById.get();
    }

    public List<Loan> getLoansByBank(Integer idBank) {
        return loanRepository.findLoanByBankId(idBank);
    }

    public Page<Loan> findLoansPageableWithFilters(int page, int size, String sortField, String sortDirection, String globalFilter, String name, Integer idBank, LocalDate date, String dateComparisonType, BigDecimal amount, String amountComparisonType, PaymentStatus status, Integer idUser) {
        String jpaField;
        if ("bankName".equals(sortField)) {
            jpaField = "bank.name";
        } else {
            jpaField = sortField.isEmpty() || "null".equals(sortField) ? "id" : sortField;
        }

        Sort.Direction direction = Sort.Direction.fromString(sortDirection);
        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, jpaField));

        Page<Loan> loanWithFilters = loanRepository.findLoanWithFilters(globalFilter, name, idBank, date, dateComparisonType, amount, amountComparisonType, status, idUser, pageable);
        loanWithFilters.forEach(loan -> {
            List<LoanInstallment> loanInstallmentList = findLoanInstallmentByLoanId(loan.getId());
            loan.addLoanInstallment(loanInstallmentList);
        });

        return loanWithFilters;
    }
}
