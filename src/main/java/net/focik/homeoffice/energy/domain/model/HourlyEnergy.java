package net.focik.homeoffice.energy.domain.model;

/**
 * Energia kanału w jednej godzinie.
 *
 * @param hourStartEpoch początek godziny, epoch UTC w sekundach (wielokrotność 3600)
 * @param estimated      część energii pochodzi z rozłożenia dłuższej przerwy w odczytach (np. noc bez Synology)
 */
public record HourlyEnergy(Integer idMeterChannel, long hourStartEpoch, double energyWh, boolean estimated) {
}
