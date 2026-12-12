package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.ManualMeterReading;

public interface SaveMeterReadingUseCase {
    ManualMeterReading addReading(ManualMeterReading reading);

    ManualMeterReading updateReading(ManualMeterReading reading);
}
