package net.focik.homeoffice.finance.domain.purchase;

import lombok.*;
import net.focik.homeoffice.utils.share.PaymentStatus;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@ToString
public class Purchase {

    private Integer id;
    private int idCard;
    private int idFirm;
    private int idUser;
    private String name;
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate purchaseDate;
    private BigDecimal amount;
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate paymentDeadline;
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate paymentDate;
    private String otherInfo;
    private PaymentStatus paymentStatus;
    private String imageUrl;
    /** Id kredytu, do ktorego zakup zostal wlaczony (zob. ConvertPurchasesToLoanUseCase). Null = zwykly zakup. */
    private Integer idLoan;
    /**
     * Id raty kredytu, ktora zostala zaplacona ta karta (zob. {@code UpdateLoanUseCase.updateLoanInstallment}
     * z {@code idCard}). Zarzadzane przez system, nie przez edycje zakupu. Null = zwykly zakup.
     * Wydatek za rate powstaje dopiero przy splacie tego zakupu, z kategoria kredytu.
     */
    private Integer idLoanInstallment;
    /** Jak {@link #idLoanInstallment}, ale dla raty oplaty (zob. {@code UpdateFeeUseCase.updateFeeInstallment}). */
    private Integer idFeeInstallment;

    /** Zakup reprezentuje rate (kredytu albo oplaty) zaplacona karta - wydatek za te rate powstaje przy jego splacie. */
    public boolean paysInstallment() {
        return idLoanInstallment != null || idFeeInstallment != null;
    }

    public void changePaymentStatus(PaymentStatus paymentStatus) {
        this.paymentStatus = paymentStatus;
        if(paymentStatus.equals(PaymentStatus.PAID)){
            paymentDate=LocalDate.now();
        } else if (paymentStatus.equals(PaymentStatus.TO_PAY)) {
            paymentDate=LocalDate.MIN;
        }
    }
}