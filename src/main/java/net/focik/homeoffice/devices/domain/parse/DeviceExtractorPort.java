package net.focik.homeoffice.devices.domain.parse;

import java.util.List;

public interface DeviceExtractorPort {
    /**
     * @param documents   załączniki dotyczące jednego urządzenia
     * @param deviceTypes nazwy rodzajów z bazy - model wybiera z nich, jeśli pasują
     * @param paramNames  nazwy parametrów, które urządzenie już ma - model używa tych samych
     * @throws net.focik.homeoffice.devices.domain.exception.DeviceExtractionException model niedostępny
     * @throws net.focik.homeoffice.devices.domain.exception.DeviceNotValidException   nieobsługiwany plik
     */
    ParsedDevice extract(List<DeviceSourceDocument> documents, List<String> deviceTypes, List<String> paramNames);
}
