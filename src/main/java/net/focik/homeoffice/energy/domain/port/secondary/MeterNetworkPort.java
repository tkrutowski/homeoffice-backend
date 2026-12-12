package net.focik.homeoffice.energy.domain.port.secondary;

import net.focik.homeoffice.energy.domain.model.DiscoveredMeter;
import net.focik.homeoffice.energy.domain.model.MeterStatus;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Dostęp do urządzeń Shelly w sieci lokalnej. */
public interface MeterNetworkPort {
    /** Pusty, gdy pod adresem nic nie odpowiada albo to nie jest urządzenie Shelly. */
    Optional<DiscoveredMeter> probe(String ip);

    /** Sprawdza wiele adresów równolegle; zwraca tylko te, pod którymi jest urządzenie Shelly. */
    List<DiscoveredMeter> probeAll(List<String> ips);

    /** Odczyt liczników ({@code Shelly.GetStatus}); pusty, gdy urządzenie nie odpowiada. */
    Optional<MeterStatus> readStatus(String ip);

    /** {@link #readStatus} wielu adresów równolegle; w mapie są tylko adresy, które odpowiedziały. */
    Map<String, MeterStatus> readStatuses(Collection<String> ips);
}
