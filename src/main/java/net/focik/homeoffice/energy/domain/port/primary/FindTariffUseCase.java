package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.TariffSummary;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface FindTariffUseCase {
    /** Wszystkie wersje cenników (najnowsze pierwsze) z wyliczonymi cenami. */
    List<TariffSummary> findAllTariffs();

    TariffSummary findTariff(Integer id);

    /** Wersja taryfy {@code name} obowiązująca w dniu {@code day}. */
    Optional<TariffSummary> findValidAt(String name, LocalDate day);
}
