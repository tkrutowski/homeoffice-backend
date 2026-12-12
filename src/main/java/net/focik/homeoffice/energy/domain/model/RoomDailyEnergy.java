package net.focik.homeoffice.energy.domain.model;

import java.time.LocalDate;

/** Zużycie pokoju w jednym dniu (czas polski). */
public record RoomDailyEnergy(Integer idRoom, LocalDate day, double energyWh) {
}
