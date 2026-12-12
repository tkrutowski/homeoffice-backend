package net.focik.homeoffice.energy.domain.port.secondary;

import net.focik.homeoffice.energy.domain.model.ManualMeterReading;

import java.util.List;
import java.util.Optional;

public interface ManualReadingRepository {
    ManualMeterReading save(ManualMeterReading reading);

    Optional<ManualMeterReading> findById(Integer id);

    List<ManualMeterReading> findAll();

    void delete(Integer id);
}
