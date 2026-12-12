package net.focik.homeoffice.energy.infrastructure.jpa;

import net.focik.homeoffice.energy.infrastructure.dto.MeterChannelDbDto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface MeterChannelDtoRepository extends JpaRepository<MeterChannelDbDto, Integer> {
    List<MeterChannelDbDto> findByPowerMeterId(Integer idPowerMeter);
}
