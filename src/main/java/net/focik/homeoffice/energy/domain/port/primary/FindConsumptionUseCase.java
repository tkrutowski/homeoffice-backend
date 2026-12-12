package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.ConsumptionPoint;
import net.focik.homeoffice.energy.domain.model.Granularity;
import net.focik.homeoffice.energy.domain.model.MeasuredEnergy;
import net.focik.homeoffice.energy.domain.model.RoomDailyConsumption;

import java.time.LocalDate;
import java.util.List;

public interface FindConsumptionUseCase {
    /**
     * Zużycie każdego kanału w okresach od {@code from} do {@code to} włącznie (dni w czasie polskim).
     * Okresy bez zużycia są pomijane.
     */
    List<ConsumptionPoint> findConsumption(LocalDate from, LocalDate to, Granularity granularity);

    /** Jak {@link #findConsumption(LocalDate, LocalDate, Granularity)}, ale tylko kanał {@code idMeterChannel} ({@code null} = wszystkie). */
    List<ConsumptionPoint> findConsumption(LocalDate from, LocalDate to, Granularity granularity, Integer idMeterChannel);

    /**
     * Dzienne zużycie pokoi od {@code from} do {@code to} włącznie. Dni przed startem kolektora pochodzą
     * z wgranych eksportów Shelly Cloud, od startu kolektora - z własnych pomiarów (wg obecnego pokoju kanału).
     */
    List<RoomDailyConsumption> findRoomDaily(LocalDate from, LocalDate to);

    /**
     * Suma pomiarów (wszystkie kanały) w odcinku {@code [fromEpoch, toEpoch)} (sekundy UTC): pełne dni z
     * {@link #findRoomDaily} (import z chmury albo kolektor), niepełne dni na końcach - z godzin kolektora.
     */
    MeasuredEnergy measuredBetween(long fromEpoch, long toEpoch);
}
