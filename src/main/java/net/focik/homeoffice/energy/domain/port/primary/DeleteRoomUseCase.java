package net.focik.homeoffice.energy.domain.port.primary;

public interface DeleteRoomUseCase {
    /** Kanały usuwanego pokoju zostają "bez pokoju". */
    void deleteRoom(Integer id);
}
