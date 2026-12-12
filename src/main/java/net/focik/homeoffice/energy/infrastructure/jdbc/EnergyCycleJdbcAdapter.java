package net.focik.homeoffice.energy.infrastructure.jdbc;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.model.EnergyCycle;
import net.focik.homeoffice.energy.domain.port.secondary.EnergyCycleRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class EnergyCycleJdbcAdapter implements EnergyCycleRepository {

    private static final String INSERT = """
            INSERT INTO energy_cycle (id_meter_channel, started_at_epoch, ended_at_epoch, energy_wh, peak_power_w)
            VALUES (?, ?, ?, ?, ?)""";
    private static final String FIND = """
            SELECT id, id_meter_channel, started_at_epoch, ended_at_epoch, energy_wh, peak_power_w
            FROM energy_cycle WHERE started_at_epoch >= ? AND started_at_epoch < ?""";
    private static final RowMapper<EnergyCycle> ROW = (rs, i) -> new EnergyCycle(
            rs.getLong("id"), rs.getInt("id_meter_channel"), rs.getLong("started_at_epoch"), rs.getLong("ended_at_epoch"),
            rs.getBigDecimal("energy_wh").doubleValue(), rs.getBigDecimal("peak_power_w").doubleValue());

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void save(EnergyCycle cycle) {
        jdbcTemplate.update(INSERT, cycle.idMeterChannel(), cycle.startedAtEpoch(), cycle.endedAtEpoch(),
                BigDecimal.valueOf(cycle.energyWh()).setScale(3, RoundingMode.HALF_UP),
                BigDecimal.valueOf(cycle.peakPowerW()).setScale(1, RoundingMode.HALF_UP));
    }

    @Override
    public List<EnergyCycle> find(long fromEpoch, long toEpoch, Integer idMeterChannel) {
        if (idMeterChannel == null) {
            return jdbcTemplate.query(FIND + " ORDER BY started_at_epoch", ROW, fromEpoch, toEpoch);
        }
        return jdbcTemplate.query(FIND + " AND id_meter_channel = ? ORDER BY started_at_epoch", ROW, fromEpoch, toEpoch, idMeterChannel);
    }
}
