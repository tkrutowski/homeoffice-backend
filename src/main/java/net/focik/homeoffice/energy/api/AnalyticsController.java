package net.focik.homeoffice.energy.api;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.model.EnergyAnalytics.*;
import net.focik.homeoffice.energy.domain.port.primary.GetEnergyAnalyticsUseCase;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Analizy (etap 6): mapa cieplna, symulacja taryf, trend zużycia bazowego, cykle, zmiany zużycia. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/energy/analytics")
public class AnalyticsController {

    private final GetEnergyAnalyticsUseCase analytics;

    @GetMapping("/heatmap")
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<Heatmap> heatmap(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                           @RequestParam(required = false) Integer idRoom,
                                           @RequestParam(required = false) Integer idMeterChannel) {
        return ResponseEntity.ok(analytics.heatmap(from, to, idRoom, idMeterChannel));
    }

    @GetMapping("/tariffs")
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<TariffSimulation> tariffs(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(analytics.simulateTariffs(from, to));
    }

    @GetMapping("/base-load")
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<List<BaseLoadMonth>> baseLoad(@RequestParam(defaultValue = "12") int months) {
        return ResponseEntity.ok(analytics.baseLoadTrend(months));
    }

    @GetMapping("/cycles")
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<List<CycleStats>> cycles(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(analytics.cycleStats(from, to));
    }

    @GetMapping("/changes")
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<List<ConsumptionChange>> changes(@RequestParam(defaultValue = "30") int days) {
        return ResponseEntity.ok(analytics.consumptionChanges(days));
    }
}
