package net.focik.homeoffice.energy.infrastructure.jpa;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.model.MeterChannel;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.infrastructure.dto.PowerMeterDbDto;
import net.focik.homeoffice.energy.infrastructure.mapper.JpaEnergyMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class MeterChannelRepositoryAdapter implements MeterChannelRepository {

    private final MeterChannelDtoRepository meterChannelDtoRepository;
    private final PowerMeterDtoRepository powerMeterDtoRepository;
    private final JpaEnergyMapper mapper;

    @Override
    public MeterChannel save(MeterChannel channel) {
        Integer idPowerMeter = channel.getPowerMeter() == null ? null : channel.getPowerMeter().getId();
        if (idPowerMeter == null) {
            throw new IllegalArgumentException("Kanał pomiarowy bez zapisanego urządzenia Shelly");
        }
        PowerMeterDbDto powerMeter = powerMeterDtoRepository.findById(idPowerMeter)
                .orElseThrow(() -> new IllegalArgumentException("Nie ma urządzenia Shelly o id " + idPowerMeter));
        return mapper.toDomain(meterChannelDtoRepository.save(mapper.toDto(channel, powerMeter)));
    }

    @Override
    public Optional<MeterChannel> findById(Integer id) {
        return meterChannelDtoRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    public List<MeterChannel> findAll() {
        return meterChannelDtoRepository.findAll().stream().map(mapper::toDomain).toList();
    }

    @Override
    public List<MeterChannel> findByPowerMeterId(Integer idPowerMeter) {
        return meterChannelDtoRepository.findByPowerMeterId(idPowerMeter).stream().map(mapper::toDomain).toList();
    }

    @Override
    public void delete(Integer id) {
        meterChannelDtoRepository.deleteById(id);
    }
}
