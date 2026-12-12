package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.Tariff;
import net.focik.homeoffice.energy.domain.model.TariffSummary;

import java.time.LocalDate;

public interface SaveTariffUseCase {
    TariffSummary addTariff(Tariff tariff);

    TariffSummary updateTariff(Tariff tariff);

    /**
     * Nowa wersja cennika z cen na rachunku (każda pozycja z ceną > 0 to składnik; przy kilku podokresach - ceny
     * z ostatniego). {@code validFrom == null} = data najnowszego podokresu rachunku, a gdy jej brak - początek okresu.
     */
    TariffSummary createFromBill(Integer idBill, LocalDate validFrom);
}
