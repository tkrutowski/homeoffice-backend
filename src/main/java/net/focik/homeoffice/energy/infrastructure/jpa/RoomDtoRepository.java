package net.focik.homeoffice.energy.infrastructure.jpa;

import net.focik.homeoffice.energy.infrastructure.dto.RoomDbDto;
import org.springframework.data.jpa.repository.JpaRepository;

interface RoomDtoRepository extends JpaRepository<RoomDbDto, Integer> {
}
