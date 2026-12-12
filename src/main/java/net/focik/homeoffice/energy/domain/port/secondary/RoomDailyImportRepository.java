package net.focik.homeoffice.energy.domain.port.secondary;

import net.focik.homeoffice.energy.domain.model.RoomDailyEnergy;

import java.time.LocalDate;
import java.util.List;

public interface RoomDailyImportRepository {
    /** Zapisuje dni; dla dnia, który już jest, zostaje większa wartość. */
    void saveKeepingMax(List<RoomDailyEnergy> days);

    List<RoomDailyEnergy> find(LocalDate from, LocalDate to);
}
