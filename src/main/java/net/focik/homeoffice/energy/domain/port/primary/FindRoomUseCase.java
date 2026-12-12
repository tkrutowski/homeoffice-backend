package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.Room;
import net.focik.homeoffice.energy.domain.model.RoomOverview;

import java.util.List;

public interface FindRoomUseCase {
    Room findRoom(Integer id);

    /** Pokoje w kolejności {@code sortOrder}, potem nazwy, z liczbą kanałów. */
    List<RoomOverview> findAllRooms();
}
