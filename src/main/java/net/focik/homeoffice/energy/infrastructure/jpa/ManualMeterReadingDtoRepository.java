package net.focik.homeoffice.energy.infrastructure.jpa;

import net.focik.homeoffice.energy.infrastructure.dto.ManualMeterReadingDbDto;
import org.springframework.data.jpa.repository.JpaRepository;

interface ManualMeterReadingDtoRepository extends JpaRepository<ManualMeterReadingDbDto, Integer> {
}
