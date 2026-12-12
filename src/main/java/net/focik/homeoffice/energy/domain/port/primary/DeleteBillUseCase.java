package net.focik.homeoffice.energy.domain.port.primary;

public interface DeleteBillUseCase {
    /** Usuwa rachunek i jego plik PDF w S3. */
    void deleteBill(Integer id);
}
