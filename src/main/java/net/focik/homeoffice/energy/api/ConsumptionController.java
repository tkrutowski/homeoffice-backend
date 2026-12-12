package net.focik.homeoffice.energy.api;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.model.ConsumptionPoint;
import net.focik.homeoffice.energy.domain.model.Granularity;
import net.focik.homeoffice.energy.domain.model.RoomDailyConsumption;
import net.focik.homeoffice.energy.domain.port.primary.FindConsumptionUseCase;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/energy/consumption")
public class ConsumptionController {

    private final FindConsumptionUseCase findConsumptionUseCase;

    /**
     * Np. {@code ?from=2026-12-01&to=2026-12-11&granularity=DAY}; daty włącznie, czas polski.
     * {@code idMeterChannel} zawęża do jednego kanału (szczegóły urządzenia); nieznany kanał = pusta lista.
     */
    @GetMapping
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<List<ConsumptionPoint>> getConsumption(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "DAY") Granularity granularity,
            @RequestParam(required = false) Integer idMeterChannel) {
        return ResponseEntity.ok(findConsumptionUseCase.findConsumption(from, to, granularity, idMeterChannel));
    }

    /** Dzienne zużycie pokoi: przed startem kolektora z importu Shelly Cloud, potem z pomiarów ({@code source}). */
    @GetMapping("/rooms")
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<List<RoomDailyConsumption>> getRoomDaily(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(findConsumptionUseCase.findRoomDaily(from, to));
    }
}
