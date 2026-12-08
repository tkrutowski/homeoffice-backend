package net.focik.homeoffice.devices.domain.port.primary;

import net.focik.homeoffice.devices.domain.model.ComputerType;

public interface DeleteComputerUseCase {

    void deleteComputer(Integer idComputer, ComputerType type);
}
