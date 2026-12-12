package net.focik.homeoffice.energy.infrastructure.jpa;

import net.focik.homeoffice.energy.infrastructure.dto.PowerMeterDbDto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

interface PowerMeterDtoRepository extends JpaRepository<PowerMeterDbDto, Integer> {
    Optional<PowerMeterDbDto> findByShellyId(String shellyId);
}
