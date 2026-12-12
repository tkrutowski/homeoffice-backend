package net.focik.homeoffice.energy.infrastructure.jdbc;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.model.HourlyEnergy;
import net.focik.homeoffice.energy.domain.port.secondary.MeterReadingRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;

/**
 * Historia godzinowa przez JDBC: upsert z sumowaniem ({@code ON DUPLICATE KEY UPDATE energy_wh = energy_wh + ...})
 * nie ma odpowiednika w JPA, a punkt odniesienia licznika aktualizujemy tu, w tej samej transakcji.
 */
@Repository
@RequiredArgsConstructor
public class MeterReadingJdbcAdapter implements MeterReadingRepository {

    private static final String ADD_ENERGY = """
            INSERT INTO energy_hourly (id_meter_channel, hour_start_epoch, energy_wh, estimated)
            VALUES (?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE energy_wh = energy_wh + VALUES(energy_wh),
                                    estimated = estimated | VALUES(estimated)""";
    private static final String UPDATE_BASELINE = """
            UPDATE energy_meter_channel SET last_energy_total_wh = ?, last_reading_epoch = ? WHERE id = ?""";
    private static final String FIND_HOURLY = """
            SELECT id_meter_channel, hour_start_epoch, energy_wh, estimated
            FROM energy_hourly
            WHERE hour_start_epoch >= ? AND hour_start_epoch < ?
            ORDER BY hour_start_epoch, id_meter_channel""";

    private static final String FIND_HOURLY_OF_CHANNEL = """
            SELECT id_meter_channel, hour_start_epoch, energy_wh, estimated
            FROM energy_hourly
            WHERE id_meter_channel = ? AND hour_start_epoch >= ? AND hour_start_epoch < ?
            ORDER BY hour_start_epoch""";

    private final JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public void record(Integer idMeterChannel, double energyTotalWh, long readingEpoch, List<HourlyEnergy> energy) {
        if (!energy.isEmpty()) {
            jdbcTemplate.batchUpdate(ADD_ENERGY, energy, energy.size(), (ps, h) -> {
                ps.setInt(1, h.idMeterChannel());
                ps.setLong(2, h.hourStartEpoch());
                ps.setBigDecimal(3, wh(h.energyWh()));
                ps.setBoolean(4, h.estimated());
            });
        }
        jdbcTemplate.update(UPDATE_BASELINE, wh(energyTotalWh), readingEpoch, idMeterChannel);
    }

    @Override
    public List<HourlyEnergy> findHourly(long fromEpoch, long toEpoch) {
        return jdbcTemplate.query(FIND_HOURLY, MeterReadingJdbcAdapter::hourly, fromEpoch, toEpoch);
    }

    @Override
    public List<HourlyEnergy> findHourly(long fromEpoch, long toEpoch, int idMeterChannel) {
        return jdbcTemplate.query(FIND_HOURLY_OF_CHANNEL, MeterReadingJdbcAdapter::hourly, idMeterChannel, fromEpoch, toEpoch);
    }

    private static HourlyEnergy hourly(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new HourlyEnergy(
                rs.getInt("id_meter_channel"),
                rs.getLong("hour_start_epoch"),
                rs.getBigDecimal("energy_wh").doubleValue(),
                rs.getBoolean("estimated"));
    }

    @Override
    public Optional<Long> findFirstHourEpoch() {
        return Optional.ofNullable(jdbcTemplate.queryForObject("SELECT MIN(hour_start_epoch) FROM energy_hourly", Long.class));
    }

    private static BigDecimal wh(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP);
    }
}
