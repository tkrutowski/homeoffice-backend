package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.model.*;
import org.javamoney.moneta.Money;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Liczby z prawdziwego rachunku Enea G11 za 12.09–11.11.2026 (dwa podokresy: do 30.09 i do 11.11). */
final class EneaBillFixture {

    static final LocalDate SEP30 = LocalDate.of(2026, 9, 30);
    static final LocalDate NOV11 = LocalDate.of(2026, 11, 11);

    private EneaBillFixture() {
    }

    static Money pln(String value) {
        return Money.of(new BigDecimal(value), "PLN");
    }

    static BillLine line(EnergyCategory category, String name, LocalDate date, BillingUnit unit, String qty, String price, String amount) {
        return BillLine.builder().category(category).name(name).zone(TariffZone.ALL).lineDate(date).unit(unit)
                .quantity(new BigDecimal(qty)).unitPriceNet(pln(price)).netAmount(pln(amount)).vatRate(new BigDecimal("23")).build();
    }

    static Bill bill() {
        List<BillLine> lines = new ArrayList<>(List.of(
                line(EnergyCategory.SALE, "Energia elektryczna czynna", SEP30, BillingUnit.PER_KWH, "216", "0.5030", "108.65"),
                line(EnergyCategory.SALE, "Energia elektryczna czynna", NOV11, BillingUnit.PER_KWH, "456", "0.5030", "229.37"),
                line(EnergyCategory.DISTRIBUTION, "Opłata stała sieciowa - układ 3-fazowy", NOV11, BillingUnit.PER_MONTH, "2", "10.4100", "20.82"),
                line(EnergyCategory.DISTRIBUTION, "Opłata mocowa > 2800 kWh", NOV11, BillingUnit.PER_MONTH, "2", "24.0500", "48.10"),
                line(EnergyCategory.DISTRIBUTION, "Opłata zmienna sieciowa", SEP30, BillingUnit.PER_KWH, "216", "0.2456", "53.05"),
                line(EnergyCategory.DISTRIBUTION, "Opłata zmienna sieciowa", NOV11, BillingUnit.PER_KWH, "456", "0.2456", "111.99"),
                line(EnergyCategory.DISTRIBUTION, "Opłata jakościowa", SEP30, BillingUnit.PER_KWH, "216", "0.0332", "7.17"),
                line(EnergyCategory.DISTRIBUTION, "Opłata jakościowa", NOV11, BillingUnit.PER_KWH, "456", "0.0332", "15.14"),
                line(EnergyCategory.DISTRIBUTION, "Opłata OZE", SEP30, BillingUnit.PER_KWH, "216", "0.0073", "1.58"),
                line(EnergyCategory.DISTRIBUTION, "Opłata OZE", NOV11, BillingUnit.PER_KWH, "456", "0.0073", "3.33"),
                line(EnergyCategory.DISTRIBUTION, "Opłata kogeneracyjna", SEP30, BillingUnit.PER_KWH, "216", "0.0030", "0.65"),
                line(EnergyCategory.DISTRIBUTION, "Opłata kogeneracyjna", NOV11, BillingUnit.PER_KWH, "456", "0.0030", "1.37"),
                line(EnergyCategory.DISTRIBUTION, "Opłata abonamentowa", NOV11, BillingUnit.PER_MONTH, "2", "0.0000", "0.00")));
        List<BillReading> readings = new ArrayList<>(List.of(
                BillReading.builder().meterNumber("56677797").zone(TariffZone.ALL).readingDate(SEP30)
                        .previousKwh(new BigDecimal("12305")).currentKwh(new BigDecimal("12521")).multiplier(BigDecimal.ONE)
                        .quantityKwh(new BigDecimal("216")).lossesKwh(BigDecimal.ZERO).method("Zdalny").build(),
                BillReading.builder().meterNumber("56677797").zone(TariffZone.ALL).readingDate(NOV11)
                        .previousKwh(new BigDecimal("12521")).currentKwh(new BigDecimal("12977")).multiplier(BigDecimal.ONE)
                        .quantityKwh(new BigDecimal("456")).lossesKwh(BigDecimal.ZERO).method("Zdalny").build()));
        return Bill.builder().periodFrom(LocalDate.of(2026, 9, 12)).periodTo(NOV11).tariffName("G11")
                .consumptionKwh(new BigDecimal("672")).netTotal(pln("601.22")).vatTotal(pln("138.28")).grossTotal(pln("739.50"))
                .exciseAmount(pln("3.36")).annualKwh(new BigDecimal("3996")).priorPeriodKwh(new BigDecimal("692"))
                .readings(readings).lines(lines).build();
    }
}
