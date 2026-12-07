package net.focik.homeoffice.devices.domain.parse;

import java.util.List;

/**
 * Wynik odczytu urządzenia przez model - propozycja do formularza, nic nie jest zapisane.
 *
 * @param isDevice false, gdy w załącznikach nie ma informacji o urządzeniu
 * @param fields   pola formularza; daty jako YYYY-MM-DD, kwota z kropką dziesiętną
 * @param params   parametry techniczne
 * @param notes    uwagi modelu po polsku
 */
public record ParsedDevice(boolean isDevice, List<Field> fields, List<Param> params, List<String> notes) {

    /** @param source skąd wartość: nazwa załącznika albo „tekst” */
    public record Field(String field, String value, String source) {
    }

    public record Param(String name, String value, String source) {
    }
}
