package net.focik.homeoffice.energy.infrastructure.jpa;

import net.focik.homeoffice.energy.infrastructure.dto.BillDbDto;
import org.springframework.data.jpa.repository.JpaRepository;

interface BillDtoRepository extends JpaRepository<BillDbDto, Integer> {
}
