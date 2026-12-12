package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.model.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static net.focik.homeoffice.energy.domain.service.EneaBillFixture.pln;

/** Cenniki Enea od 1.10.2026 - te same stawki co w migracji V24. */
final class EneaTariffsFixture {

    private EneaTariffsFixture() {
    }

    private static TariffComponent c(String name, EnergyCategory category, BillingUnit billing, TariffZone zone, String price) {
        return TariffComponent.builder().name(name).category(category).billing(billing).zone(zone).netPrice(pln(price))
                .vatRate(new BigDecimal("23")).build();
    }

    private static List<TariffComponent> common(String fixed) {
        return new ArrayList<>(List.of(
                c("Opłata jakościowa", EnergyCategory.DISTRIBUTION, BillingUnit.PER_KWH, TariffZone.ALL, "0.0332"),
                c("Opłata OZE", EnergyCategory.DISTRIBUTION, BillingUnit.PER_KWH, TariffZone.ALL, "0.0073"),
                c("Opłata kogeneracyjna", EnergyCategory.DISTRIBUTION, BillingUnit.PER_KWH, TariffZone.ALL, "0.0030"),
                c("Opłata stała sieciowa - układ 3-fazowy", EnergyCategory.DISTRIBUTION, BillingUnit.PER_MONTH, TariffZone.ALL, fixed),
                c("Opłata mocowa > 2800 kWh", EnergyCategory.DISTRIBUTION, BillingUnit.PER_MONTH, TariffZone.ALL, "24.0500")));
    }

    static Tariff g11() {
        List<TariffComponent> list = common("10.4100");
        list.add(c("Energia elektryczna czynna", EnergyCategory.SALE, BillingUnit.PER_KWH, TariffZone.ALL, "0.5030"));
        list.add(c("Opłata zmienna sieciowa", EnergyCategory.DISTRIBUTION, BillingUnit.PER_KWH, TariffZone.ALL, "0.2456"));
        return Tariff.builder().name("G11").validFrom(LocalDate.of(2026, 10, 1)).components(list).build();
    }

    static Tariff zoned(String name, String fixed, String saleDay, String saleNight, String distDay, String distNight) {
        List<TariffComponent> list = common(fixed);
        list.add(c("Energia elektryczna czynna", EnergyCategory.SALE, BillingUnit.PER_KWH, TariffZone.DAY, saleDay));
        list.add(c("Energia elektryczna czynna", EnergyCategory.SALE, BillingUnit.PER_KWH, TariffZone.NIGHT, saleNight));
        list.add(c("Opłata zmienna sieciowa", EnergyCategory.DISTRIBUTION, BillingUnit.PER_KWH, TariffZone.DAY, distDay));
        list.add(c("Opłata zmienna sieciowa", EnergyCategory.DISTRIBUTION, BillingUnit.PER_KWH, TariffZone.NIGHT, distNight));
        return Tariff.builder().name(name).validFrom(LocalDate.of(2026, 10, 1)).components(list).build();
    }

    static Tariff g12() {
        return zoned("G12", "14.5600", "0.5829", "0.3419", "0.2779", "0.0913");
    }

    static Tariff g12w() {
        return zoned("G12w", "26.2300", "0.6568", "0.3515", "0.2702", "0.0813");
    }
}
