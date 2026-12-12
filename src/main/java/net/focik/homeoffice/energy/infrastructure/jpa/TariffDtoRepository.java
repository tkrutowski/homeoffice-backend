package net.focik.homeoffice.energy.infrastructure.jpa;

import net.focik.homeoffice.energy.infrastructure.dto.TariffDbDto;
import org.springframework.data.jpa.repository.JpaRepository;

interface TariffDtoRepository extends JpaRepository<TariffDbDto, Integer> {
}
