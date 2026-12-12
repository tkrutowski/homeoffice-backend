package net.focik.homeoffice.energy.domain.model;

import java.util.List;

/**
 * Prośba o dodanie kanałów jednego urządzenia Shelly (z listy skanu albo po podaniu adresu).
 * Model, ID i firmware odczytujemy z urządzenia pod {@code ip} w chwili zapisu.
 */
public record NewMeterDevice(String ip, List<NewChannel> channels) {

    /**
     * @param name              pusta = nazwa z urządzenia, a gdy jej brak - model
     * @param active            {@code null} = aktywny
     * @param workingThresholdW {@code null} = domyślny próg
     */
    public record NewChannel(
            String component,
            String name,
            Integer idRoom,
            Integer idDevice,
            Boolean active,
            Integer workingThresholdW) {
    }
}
