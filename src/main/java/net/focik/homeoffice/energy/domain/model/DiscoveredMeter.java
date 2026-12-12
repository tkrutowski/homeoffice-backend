package net.focik.homeoffice.energy.domain.model;

import java.util.List;

/**
 * Urządzenie Shelly znalezione w sieci lokalnej (skan albo sprawdzenie jednego adresu).
 *
 * @param name       nazwa zapisana w samym urządzeniu ({@code sys.device.name}), może być {@code null}
 * @param idPowerMeter id w bazie, gdy urządzenie jest już dodane (choć jednym kanałem), inaczej {@code null}
 */
public record DiscoveredMeter(
        String shellyId,
        String ip,
        String mac,
        String model,
        String app,
        Integer gen,
        String firmware,
        String name,
        MeterSupport support,
        List<DiscoveredChannel> channels,
        Integer idPowerMeter) {

    public DiscoveredMeter withAdded(Integer idPowerMeter, List<DiscoveredChannel> channels) {
        return new DiscoveredMeter(shellyId, ip, mac, model, app, gen, firmware, name, support, channels, idPowerMeter);
    }
}
