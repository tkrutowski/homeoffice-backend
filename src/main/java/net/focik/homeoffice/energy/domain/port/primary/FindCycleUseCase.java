package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.EnergyCycle;

import java.time.LocalDate;
import java.util.List;

public interface FindCycleUseCase {
    /** Cykle rozpoczęte od {@code from} do {@code to} włącznie (czas polski), opcjonalnie jednego kanału. */
    List<EnergyCycle> findCycles(LocalDate from, LocalDate to, Integer idMeterChannel);
}
