package net.focik.homeoffice.energy.domain.model;

/**
 * Kanał pomiarowy znaleziony w urządzeniu.
 *
 * @param name           nazwa kanału z konfiguracji urządzenia (np. {@code switch:0.name}), może być {@code null}
 * @param powerW         moc w chwili odczytu (W)
 * @param energyTotalWh  licznik energii urządzenia ({@code aenergy.total}, Wh)
 * @param idMeterChannel id w bazie, gdy ten kanał jest już dodany, inaczej {@code null}
 */
public record DiscoveredChannel(
        String component,
        String name,
        Double powerW,
        Double energyTotalWh,
        Integer idMeterChannel) {

    public DiscoveredChannel withIdMeterChannel(Integer idMeterChannel) {
        return new DiscoveredChannel(component, name, powerW, energyTotalWh, idMeterChannel);
    }
}
