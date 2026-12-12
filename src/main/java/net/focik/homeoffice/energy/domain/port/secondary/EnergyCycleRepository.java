package net.focik.homeoffice.energy.domain.port.secondary;

import net.focik.homeoffice.energy.domain.model.EnergyCycle;

import java.util.List;

public interface EnergyCycleRepository {
    void save(EnergyCycle cycle);

    /** Cykle rozpoczęte w {@code [fromEpoch, toEpoch)}; {@code idMeterChannel == null} = wszystkich kanałów. */
    List<EnergyCycle> find(long fromEpoch, long toEpoch, Integer idMeterChannel);
}
