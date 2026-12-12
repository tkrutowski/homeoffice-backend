package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.Bill;
import net.focik.homeoffice.energy.domain.model.BillAnalysis;
import net.focik.homeoffice.energy.domain.model.BillDocument;

public interface SaveBillUseCase {
    /** Odczyt rachunku z PDF / zdjęcia przez Claude - nic nie zapisuje, zwraca podgląd z kontrolą. */
    BillAnalysis parseBill(BillDocument document);

    /** Kontrola rachunku przed zapisem (np. po poprawkach w podglądzie) - nic nie zapisuje. */
    BillAnalysis checkBill(Bill bill);

    BillAnalysis addBill(Bill bill);

    BillAnalysis updateBill(Bill bill);
}
