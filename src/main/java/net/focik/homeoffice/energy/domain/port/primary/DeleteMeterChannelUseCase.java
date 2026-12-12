package net.focik.homeoffice.energy.domain.port.primary;

public interface DeleteMeterChannelUseCase {
    /** Usuwa kanał; urządzenie Shelly bez żadnego kanału też znika z bazy. */
    void deleteChannel(Integer id);
}
