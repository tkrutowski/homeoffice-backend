package net.focik.homeoffice.energy.infrastructure.jpa;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.model.PowerMeter;
import net.focik.homeoffice.energy.domain.port.secondary.PowerMeterRepository;
import net.focik.homeoffice.energy.infrastructure.mapper.JpaEnergyMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class PowerMeterRepositoryAdapter implements PowerMeterRepository {

    private final PowerMeterDtoRepository powerMeterDtoRepository;
    private final JpaEnergyMapper mapper;

    @Override
    public PowerMeter save(PowerMeter powerMeter) {
        return mapper.toDomain(powerMeterDtoRepository.save(mapper.toDto(powerMeter)));
    }

    @Override
    public Optional<PowerMeter> findByShellyId(String shellyId) {
        return powerMeterDtoRepository.findByShellyId(shellyId).map(mapper::toDomain);
    }

    @Override
    public List<PowerMeter> findAll() {
        return powerMeterDtoRepository.findAll().stream().map(mapper::toDomain).toList();
    }

    @Override
    public void delete(Integer id) {
        powerMeterDtoRepository.deleteById(id);
    }
}
