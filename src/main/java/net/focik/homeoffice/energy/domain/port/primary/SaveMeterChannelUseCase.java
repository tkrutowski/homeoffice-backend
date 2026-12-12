package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.MeterChannel;
import net.focik.homeoffice.energy.domain.model.NewMeterDevice;

import java.util.List;

public interface SaveMeterChannelUseCase {
    /**
     * Dodaje kanały kilku urządzeń naraz (lista ze skanu). Każde urządzenie jest odpytywane pod
     * podanym adresem; najpierw sprawdzane jest wszystko, dopiero potem zapis - błąd w jednym
     * urządzeniu nie zostawia połowy listy w bazie.
     */
    List<MeterChannel> addChannels(List<NewMeterDevice> devices);

    /** Zmienia nazwę, pokój, powiązanie z urządzeniem, aktywność i próg; komponent i urządzenie Shelly zostają. */
    MeterChannel updateChannel(MeterChannel channel);
}
