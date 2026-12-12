package net.focik.homeoffice.energy.infrastructure.jpa;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.model.ManualMeterReading;
import net.focik.homeoffice.energy.domain.port.secondary.ManualReadingRepository;
import net.focik.homeoffice.energy.infrastructure.dto.ManualMeterReadingDbDto;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ManualReadingRepositoryAdapter implements ManualReadingRepository {

    private final ManualMeterReadingDtoRepository repository;

    @Override
    public ManualMeterReading save(ManualMeterReading reading) {
        return toDomain(repository.save(ManualMeterReadingDbDto.builder().id(reading.getId()).readingDate(reading.getReadingDate())
                .readingTime(reading.getReadingTime()).valueKwh(reading.getValueKwh()).note(reading.getNote()).build()));
    }

    @Override
    public Optional<ManualMeterReading> findById(Integer id) {
        return repository.findById(id).map(ManualReadingRepositoryAdapter::toDomain);
    }

    @Override
    public List<ManualMeterReading> findAll() {
        return repository.findAll().stream().map(ManualReadingRepositoryAdapter::toDomain).toList();
    }

    @Override
    public void delete(Integer id) {
        repository.deleteById(id);
    }

    private static ManualMeterReading toDomain(ManualMeterReadingDbDto dto) {
        return ManualMeterReading.builder().id(dto.getId()).readingDate(dto.getReadingDate()).readingTime(dto.getReadingTime())
                .valueKwh(dto.getValueKwh()).note(dto.getNote()).build();
    }
}
