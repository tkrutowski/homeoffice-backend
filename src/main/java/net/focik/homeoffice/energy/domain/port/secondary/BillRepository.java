package net.focik.homeoffice.energy.domain.port.secondary;

import net.focik.homeoffice.energy.domain.model.Bill;

import java.util.List;
import java.util.Optional;

public interface BillRepository {
    Bill save(Bill bill);

    Optional<Bill> findById(Integer id);

    List<Bill> findAll();

    void delete(Integer id);
}
