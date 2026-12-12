package net.focik.homeoffice.energy.domain.model;

/** Zakończony cykl pracy urządzenia (czasy: epoch UTC w sekundach). */
public record EnergyCycle(Long id, Integer idMeterChannel, long startedAtEpoch, long endedAtEpoch, double energyWh, double peakPowerW) {
}
