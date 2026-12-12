package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.EnergyDashboard;

public interface GetEnergyDashboardUseCase {
    EnergyDashboard getDashboard();
}
