package net.focik.homeoffice.energy.api;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.energy.api.dto.ProbeRequest;
import net.focik.homeoffice.energy.api.dto.ScanRequest;
import net.focik.homeoffice.energy.domain.model.DiscoveredMeter;
import net.focik.homeoffice.energy.domain.port.primary.DiscoverMetersUseCase;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Wyszukiwanie urządzeń Shelly w sieci domowej. POST, bo przy okazji odświeża ostatni znany adres
 * urządzeń już dodanych. Ma sens tylko na instancji w sieci domowej (Synology).
 */
@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/energy/discovery")
public class MeterDiscoveryController {

    private final DiscoverMetersUseCase discoverMetersUseCase;

    @PostMapping("/scan")
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<List<DiscoveredMeter>> scan(@RequestBody(required = false) ScanRequest request) {
        log.info("Request to scan network for Shelly devices: {}", request);
        return ResponseEntity.ok(discoverMetersUseCase.scan(request == null ? null : request.cidr()));
    }

    @PostMapping("/probe")
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<DiscoveredMeter> probe(@RequestBody ProbeRequest request) {
        log.info("Request to probe Shelly device: {}", request);
        return ResponseEntity.ok(discoverMetersUseCase.probe(request == null ? null : request.ip()));
    }
}
