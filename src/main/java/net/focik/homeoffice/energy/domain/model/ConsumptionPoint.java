package net.focik.homeoffice.energy.domain.model;

import java.time.LocalDateTime;

/**
 * Zużycie kanału w jednym okresie.
 *
 * @param periodStart początek okresu w czasie polskim (pełna godzina, północ albo 1. dzień miesiąca)
 * @param estimated   część energii to szacunek (rozłożona przerwa w odczytach)
 */
public record ConsumptionPoint(Integer idMeterChannel, LocalDateTime periodStart, double energyWh, boolean estimated) {
}
