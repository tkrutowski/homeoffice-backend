package net.focik.homeoffice.energy.domain.model;

import java.util.Map;

/**
 * Bieżący stan urządzenia Shelly odczytany przez kolektor.
 *
 * @param mac      MAC z {@code sys.mac} - sprawdzamy, czy pod zapamiętanym adresem jest nadal to samo urządzenie
 * @param channels odczyty kanałów pomiarowych wg komponentu ({@code switch:0} ...)
 */
public record MeterStatus(String mac, Long uptimeSeconds, Map<String, ChannelReading> channels) {

    /** @param energyTotalWh narastający licznik {@code aenergy.total} (Wh) */
    public record ChannelReading(Double powerW, Double energyTotalWh, Double voltage, Double current) {

        public ChannelReading(Double powerW, Double energyTotalWh) {
            this(powerW, energyTotalWh, null, null);
        }
    }
}
