package net.focik.homeoffice.finance.infrastructure.dto;

import lombok.*;
import net.focik.homeoffice.audit.AuditableEntity;
import net.focik.homeoffice.utils.share.PaymentStatus;

import jakarta.persistence.*;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "finance_loan_installment")
@Getter
@Setter
@ToString
@Builder
public class LoanInstallmentDbDto extends AuditableEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    private Integer idLoan;
    private Integer installmentNumber;
    @Column(name = "amount_to_pay")
    private BigDecimal installmentAmountToPay;
    @Column(name = "amount_paid")
    private BigDecimal installmentAmountPaid;
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate paymentDeadline;
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate paymentDate;
    @Enumerated(EnumType.STRING)
    private PaymentStatus paymentStatus;
    private BigDecimal principalAmount;
    private BigDecimal interestAmount;
    private BigDecimal balanceAfter;
}
