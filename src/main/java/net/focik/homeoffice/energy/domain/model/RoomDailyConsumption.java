package net.focik.homeoffice.energy.domain.model;

import java.time.LocalDate;

/**
 * Dzienne zużycie pokoju z połączonych źródeł.
 *
 * @param idRoom    {@code null} = kanały bez pokoju
 * @param source    {@code COLLECTOR} - własne pomiary, {@code CLOUD_IMPORT} - eksport z Shelly Cloud (dni przed startem kolektora)
 * @param estimated część energii to szacunek (przerwa w odczytach)
 */
public record RoomDailyConsumption(Integer idRoom, LocalDate day, double energyWh, Source source, boolean estimated) {

    public enum Source { COLLECTOR, CLOUD_IMPORT }
}
