package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.Bill;
import net.focik.homeoffice.energy.domain.model.BillAnalysis;

import java.util.List;

public interface FindBillUseCase {
    /** Rachunki od najnowszego. */
    List<Bill> findAllBills();

    /** Rachunek z kontrolą (ceny vs cennik, sumy, odczyty) i porównaniem z pomiarami Shelly. */
    BillAnalysis analyzeBill(Integer id);
}
