package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.Room;

public interface SaveRoomUseCase {
    Room addRoom(Room room);

    Room updateRoom(Room room);
}
