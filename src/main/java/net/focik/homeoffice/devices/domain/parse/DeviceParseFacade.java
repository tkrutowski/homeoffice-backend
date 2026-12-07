package net.focik.homeoffice.devices.domain.parse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.devices.domain.exception.DeviceNotValidException;
import net.focik.homeoffice.devices.domain.model.DeviceType;
import net.focik.homeoffice.devices.domain.port.primary.FindDeviceTypeUseCase;
import net.focik.homeoffice.devices.domain.port.primary.ParseDeviceUseCase;
import org.springframework.stereotype.Component;

import java.util.List;

/** Odczyt danych urządzenia z załączników przez model AI. Nic nie zapisuje. */
@Slf4j
@Component
@RequiredArgsConstructor
public class DeviceParseFacade implements ParseDeviceUseCase {

    private final DeviceExtractorPort extractor;
    private final FindDeviceTypeUseCase findDeviceTypeUseCase;

    @Override
    public ParsedDevice parseDevice(List<DeviceSourceDocument> documents, List<String> paramNames) {
        if (documents == null || documents.isEmpty())
            throw new DeviceNotValidException("Dodaj zdjęcie, zrzut ekranu lub PDF albo wklej tekst.");

        List<String> types = findDeviceTypeUseCase.getAllDeviceTypes().stream().map(DeviceType::getName).toList();
        ParsedDevice parsed = extractor.extract(documents, types, paramNames == null ? List.of() : paramNames);
        log.info("Device parsed from {} document(s): {} field(s), {} parameter(s)",
                documents.size(), parsed.fields().size(), parsed.params().size());
        return parsed;
    }
}
