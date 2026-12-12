package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.EnergyAnalytics.*;

import java.time.LocalDate;
import java.util.List;

public interface GetEnergyAnalyticsUseCase {
    /** {@code idRoom} / {@code idMeterChannel} opcjonalnie (oba null = cały dom). */
    Heatmap heatmap(LocalDate from, LocalDate to, Integer idRoom, Integer idMeterChannel);

    /** Koszt taryf porównawczych (G11, G12, G12w) na danych godzinowych z okresu. */
    TariffSimulation simulateTariffs(LocalDate from, LocalDate to);

    List<BaseLoadMonth> baseLoadTrend(int months);

    List<CycleStats> cycleStats(LocalDate from, LocalDate to);

    /** Urządzenia ze zmianą średniego dziennego zużycia: ostatnie {@code days} dni vs {@code 2 × days} wcześniej. */
    List<ConsumptionChange> consumptionChanges(int days);
}
