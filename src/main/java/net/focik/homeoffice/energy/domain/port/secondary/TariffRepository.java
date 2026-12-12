package net.focik.homeoffice.energy.domain.port.secondary;

import net.focik.homeoffice.energy.domain.model.Tariff;

import java.util.List;
import java.util.Optional;

public interface TariffRepository {
    Tariff save(Tariff tariff);

    Optional<Tariff> findById(Integer id);

    List<Tariff> findAll();

    void delete(Integer id);
}
