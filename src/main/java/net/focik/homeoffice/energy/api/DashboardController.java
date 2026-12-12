package net.focik.homeoffice.energy.api;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.model.EnergyDashboard;
import net.focik.homeoffice.energy.domain.port.primary.GetEnergyDashboardUseCase;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/energy/dashboard")
public class DashboardController {

    private final GetEnergyDashboardUseCase getEnergyDashboardUseCase;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<EnergyDashboard> getDashboard() {
        return ResponseEntity.ok(getEnergyDashboardUseCase.getDashboard());
    }
}
