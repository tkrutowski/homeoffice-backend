package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.DiscoveredMeter;

import java.util.List;

public interface DiscoverMetersUseCase {
    /**
     * Skanuje sieć lokalną w poszukiwaniu urządzeń Shelly.
     *
     * @param cidr zakres, np. {@code 192.168.1.0/24} (tylko adresy prywatne, najwyżej /22);
     *             {@code null} = zakres z konfiguracji
     */
    List<DiscoveredMeter> scan(String cidr);

    /** Sprawdza jeden adres; brak urządzenia Shelly = {@code EnergyNotValidException}. */
    DiscoveredMeter probe(String ip);
}
