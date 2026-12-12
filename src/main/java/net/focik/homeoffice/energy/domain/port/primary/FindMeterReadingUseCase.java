package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.MeterReadingRow;
import net.focik.homeoffice.energy.domain.model.ReadingInterval;

import java.time.LocalDate;
import java.util.List;

public interface FindMeterReadingUseCase {
    /** Odczyty ręczne i z rachunków od {@code from} do {@code to} (null = bez ograniczenia), od najstarszego. */
    List<MeterReadingRow> findReadings(LocalDate from, LocalDate to);

    /** Zużycie między kolejnymi odczytami z porównaniem z pomiarami Shelly, od najstarszego. */
    List<ReadingInterval> findIntervals(LocalDate from, LocalDate to);
}
