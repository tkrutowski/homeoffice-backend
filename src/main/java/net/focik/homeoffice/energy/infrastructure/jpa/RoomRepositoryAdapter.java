package net.focik.homeoffice.energy.infrastructure.jpa;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.model.Room;
import net.focik.homeoffice.energy.domain.port.secondary.RoomRepository;
import net.focik.homeoffice.energy.infrastructure.mapper.JpaEnergyMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class RoomRepositoryAdapter implements RoomRepository {

    private final RoomDtoRepository roomDtoRepository;
    private final JpaEnergyMapper mapper;

    @Override
    public Room save(Room room) {
        return mapper.toDomain(roomDtoRepository.save(mapper.toDto(room)));
    }

    @Override
    public Optional<Room> findById(Integer id) {
        return roomDtoRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    public List<Room> findAll() {
        return roomDtoRepository.findAll().stream().map(mapper::toDomain).toList();
    }

    @Override
    public void delete(Integer id) {
        // Kanały pokoju zostają "bez pokoju" - robi to klucz obcy (ON DELETE SET NULL).
        roomDtoRepository.deleteById(id);
    }
}
