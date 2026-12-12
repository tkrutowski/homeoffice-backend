package net.focik.homeoffice.energy.infrastructure.jpa;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.model.Tariff;
import net.focik.homeoffice.energy.domain.port.secondary.TariffRepository;
import net.focik.homeoffice.energy.infrastructure.mapper.JpaEnergyBillMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class TariffRepositoryAdapter implements TariffRepository {

    private final TariffDtoRepository tariffDtoRepository;
    private final JpaEnergyBillMapper mapper;

    @Override
    @Transactional
    public Tariff save(Tariff tariff) {
        // Składniki zastępowane w całości (orphanRemoval) - prościej niż dopasowywać zmienione wiersze.
        return mapper.toDomain(tariffDtoRepository.save(mapper.toDto(tariff)));
    }

    @Override
    public Optional<Tariff> findById(Integer id) {
        return tariffDtoRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    public List<Tariff> findAll() {
        return tariffDtoRepository.findAll().stream().map(mapper::toDomain).toList();
    }

    @Override
    public void delete(Integer id) {
        tariffDtoRepository.deleteById(id);
    }
}
