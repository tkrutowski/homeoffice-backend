package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.HistoryImportResult;

public interface ImportEnergyHistoryUseCase {
    /** Wgrywa eksport CSV z panelu Shelly Cloud (zużycie pokoi, dzienne albo godzinowe). */
    HistoryImportResult importCloudExport(byte[] content);
}
