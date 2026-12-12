package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.MeterChannel;

import java.util.List;

public interface FindMeterChannelUseCase {
    MeterChannel findChannel(Integer id);

    List<MeterChannel> findAllChannels();
}
