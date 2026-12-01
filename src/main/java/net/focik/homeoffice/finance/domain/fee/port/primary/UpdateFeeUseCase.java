package net.focik.homeoffice.finance.domain.fee.port.primary;

import net.focik.homeoffice.finance.domain.fee.Fee;
import net.focik.homeoffice.finance.domain.fee.FeeInstallment;
import net.focik.homeoffice.utils.share.PaymentStatus;

public interface UpdateFeeUseCase {
    Fee updateFeeStatus(int idFee, PaymentStatus paymentStatus);

    Fee updateFee(Fee fee);

    /**
     * @param idCard karta kredytowa, ktora zaplacono rate (null = z konta) - zob. {@code FeeFacade}.
     */
    FeeInstallment updateFeeInstallment(FeeInstallment feeInstallment, Integer idCard);
}
