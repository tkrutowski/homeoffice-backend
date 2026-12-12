package net.focik.homeoffice.energy.domain.port.secondary;

import net.focik.homeoffice.energy.domain.model.PowerMeter;

import java.util.List;
import java.util.Optional;

public interface PowerMeterRepository {
    PowerMeter save(PowerMeter powerMeter);

    Optional<PowerMeter> findByShellyId(String shellyId);

    List<PowerMeter> findAll();

    void delete(Integer id);
}
