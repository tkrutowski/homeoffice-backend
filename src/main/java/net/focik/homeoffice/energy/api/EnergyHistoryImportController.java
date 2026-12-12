package net.focik.homeoffice.energy.api;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.HistoryImportResult;
import net.focik.homeoffice.energy.domain.port.primary.ImportEnergyHistoryUseCase;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/energy/history")
public class EnergyHistoryImportController {

    private static final long MAX_FILE_BYTES = 2 * 1024 * 1024;

    private final ImportEnergyHistoryUseCase importEnergyHistoryUseCase;

    /** Eksport CSV z panelu Shelly Cloud (Energia → Historia → Pobierz), pole multipart {@code file}. */
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<HistoryImportResult> importCloudExport(@RequestPart("file") MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new EnergyNotValidException("Wybierz plik eksportu z panelu Shelly");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new EnergyNotValidException("Plik jest za duży - eksport z panelu Shelly ma kilka-kilkadziesiąt kB");
        }
        log.info("Request to import Shelly Cloud export {} ({} B)", file.getOriginalFilename(), file.getSize());
        return ResponseEntity.ok(importEnergyHistoryUseCase.importCloudExport(file.getBytes()));
    }
}
