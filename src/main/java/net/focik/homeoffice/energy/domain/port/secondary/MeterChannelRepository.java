package net.focik.homeoffice.energy.domain.port.secondary;

import net.focik.homeoffice.energy.domain.model.MeterChannel;

import java.util.List;
import java.util.Optional;

public interface MeterChannelRepository {
    MeterChannel save(MeterChannel channel);

    Optional<MeterChannel> findById(Integer id);

    List<MeterChannel> findAll();

    List<MeterChannel> findByPowerMeterId(Integer idPowerMeter);

    void delete(Integer id);
}
