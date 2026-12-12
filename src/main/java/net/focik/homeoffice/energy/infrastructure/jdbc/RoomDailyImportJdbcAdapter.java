package net.focik.homeoffice.energy.infrastructure.jdbc;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.model.RoomDailyEnergy;
import net.focik.homeoffice.energy.domain.port.secondary.RoomDailyImportRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class RoomDailyImportJdbcAdapter implements RoomDailyImportRepository {

    // Większa wartość wygrywa: niepełny skrajny dzień jednego eksportu nie nadpisze pełnego z innego.
    private static final String UPSERT = """
            INSERT INTO energy_room_daily_import (id_room, day, energy_wh, imported_at)
            VALUES (?, ?, ?, NOW())
            ON DUPLICATE KEY UPDATE imported_at = IF(VALUES(energy_wh) > energy_wh, NOW(), imported_at),
                                    energy_wh = GREATEST(energy_wh, VALUES(energy_wh))""";
    private static final String FIND = """
            SELECT id_room, day, energy_wh FROM energy_room_daily_import
            WHERE day BETWEEN ? AND ? ORDER BY day, id_room""";

    private final JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public void saveKeepingMax(List<RoomDailyEnergy> days) {
        if (days.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(UPSERT, days, days.size(), (ps, d) -> {
            ps.setInt(1, d.idRoom());
            ps.setDate(2, Date.valueOf(d.day()));
            ps.setBigDecimal(3, BigDecimal.valueOf(d.energyWh()).setScale(3, RoundingMode.HALF_UP));
        });
    }

    @Override
    public List<RoomDailyEnergy> find(LocalDate from, LocalDate to) {
        return jdbcTemplate.query(FIND, (rs, i) -> new RoomDailyEnergy(
                rs.getInt("id_room"),
                rs.getDate("day").toLocalDate(),
                rs.getBigDecimal("energy_wh").doubleValue()), Date.valueOf(from), Date.valueOf(to));
    }
}
