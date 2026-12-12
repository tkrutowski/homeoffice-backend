package net.focik.homeoffice.energy.api;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.model.EnergyCycle;
import net.focik.homeoffice.energy.domain.model.LiveView;
import net.focik.homeoffice.energy.domain.port.primary.FindCycleUseCase;
import net.focik.homeoffice.energy.domain.port.primary.GetLivePowerUseCase;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Bez logowania każdego zapytania - frontend odpytuje {@code /live} co 2 s. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/energy")
public class LiveController {

    private final GetLivePowerUseCase getLivePowerUseCase;
    private final FindCycleUseCase findCycleUseCase;

    /** Pierwsze wywołanie bez {@code after}; kolejne z {@code after=<cursor>} z poprzedniej odpowiedzi. */
    @GetMapping("/live")
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<LiveView> getLive(@RequestParam(required = false) Long after) {
        return ResponseEntity.ok(getLivePowerUseCase.getLive(after));
    }

    @GetMapping("/cycle")
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<List<EnergyCycle>> getCycles(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer idMeterChannel) {
        return ResponseEntity.ok(findCycleUseCase.findCycles(from, to, idMeterChannel));
    }
}
