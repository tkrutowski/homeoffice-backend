package net.focik.homeoffice.energy.domain.port.secondary;

import net.focik.homeoffice.energy.domain.model.CloudExport;

/** Odczyt pliku eksportu historii z panelu Shelly Cloud. */
public interface CloudExportReader {
    /** Niepoprawny plik = {@code EnergyNotValidException}. */
    CloudExport read(byte[] content);
}
