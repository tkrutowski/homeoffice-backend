package net.focik.homeoffice.energy.domain.port.secondary;

import net.focik.homeoffice.energy.domain.model.Room;

import java.util.List;
import java.util.Optional;

public interface RoomRepository {
    Room save(Room room);

    Optional<Room> findById(Integer id);

    List<Room> findAll();

    void delete(Integer id);
}
