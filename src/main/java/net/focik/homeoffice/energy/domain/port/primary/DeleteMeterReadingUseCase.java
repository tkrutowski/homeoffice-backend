package net.focik.homeoffice.energy.domain.port.primary;

public interface DeleteMeterReadingUseCase {
    /** Tylko odczyty ręczne - odczyty z rachunku zmienia się razem z rachunkiem. */
    void deleteReading(Integer id);
}
