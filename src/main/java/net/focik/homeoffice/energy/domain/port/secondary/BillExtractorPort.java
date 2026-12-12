package net.focik.homeoffice.energy.domain.port.secondary;

import net.focik.homeoffice.energy.domain.model.BillDocument;
import net.focik.homeoffice.energy.domain.model.ParsedBill;

/** Odczyt rachunku za prąd z PDF / zdjęcia. */
public interface BillExtractorPort {
    /** Plik, który nie jest rachunkiem = {@code EnergyNotValidException}; błąd usługi = {@code BillExtractionException}. */
    ParsedBill extract(BillDocument document);
}
