package net.focik.homeoffice.energy.domain.model;

import java.time.LocalDate;
import java.util.List;

/** Dane Pulpitu: bieżący okres rozliczeniowy, prognoza, podział, próg opłaty mocowej. Koszty brutto w zł. */
public record EnergyDashboard(LocalDate today, Period period, Consumption consumption, Forecast forecast,
                              Double lastYearKwh, List<RoomShare> rooms, Double unmeasuredKwh, List<TopChannel> topChannels,
                              BaseLoad baseLoad, CapacityFee capacityFee, Price price) {

    /** @param idBill rachunek, z którego wyznaczono okres ({@code null} = brak rachunków, okres = bieżący miesiąc) */
    public record Period(LocalDate from, LocalDate to, int day, int days, Integer idBill) {
    }

    /**
     * @param meterKwh     zużycie z licznika od początku okresu do ostatniego odczytu ({@code null} = brak odczytu)
     * @param meterDate    data tego odczytu
     * @param measuredKwh  pomiary Shelly od początku okresu do teraz
     * @param estimatedKwh szacowane zużycie całego mieszkania do teraz (licznik + pomiary po odczycie / pokrycie)
     * @param coveragePercent udział pomiarów w zużyciu użyty do szacunku ({@code null} = brak podstaw, szacunek = pomiary)
     */
    public record Consumption(Double meterKwh, LocalDate meterDate, double measuredKwh, double estimatedKwh,
                              Double coveragePercent) {
    }

    public record Forecast(double kwh, double costPln, double costSoFarPln) {
    }

    /** @param idRoom {@code null} = kanały bez pokoju */
    public record RoomShare(Integer idRoom, double kwh) {
    }

    public record TopChannel(Integer idMeterChannel, String name, Integer idRoom, double kwh, double costPln) {
    }

    /** Średnia moc w nocy (1:00-5:00) z ostatnich dni - urządzenia pracujące stale. */
    public record BaseLoad(double watts, double annualKwh, double annualCostPln) {
    }

    /**
     * Opłata mocowa: próg wg zużycia z poprzedniego roku kalendarzowego.
     *
     * @param basisYear             rok, z którego zużycie ustala obecny próg (z rachunku: „Energia zużyta w roku …”)
     * @param currentYearEstimateKwh prognoza zużycia bieżącego roku - ustali próg na kolejny rok
     * @param currentTier       próg obowiązujący teraz (wg {@code basisKwh})
     * @param nextYearTier      próg na kolejny rok wg prognozy
     * @param lowerThresholdKwh granica niższego progu (dla progu > 2800 kWh = 2800); {@code null} = najniższy próg
     * @param kwhToLowerTier    o ile kWh rocznie trzeba zużyć mniej (wg prognozy), żeby wejść w niższy próg
     * @param yearlySavingsPln  roczna oszczędność brutto po zejściu do niższego progu
     */
    public record CapacityFee(Integer basisYear, Double basisKwh, List<Integer> thresholdsKwh, int currentYear,
                              Double currentYearEstimateKwh, CapacityTier currentTier, CapacityTier nextYearTier,
                              Integer lowerThresholdKwh, Double kwhToLowerTier, Double yearlySavingsPln) {
    }

    /**
     * Próg opłaty mocowej.
     *
     * @param fromKwh   dolna granica progu (zużycie roczne), {@code null} = od zera
     * @param toKwh     górna granica, {@code null} = bez górnej granicy
     * @param monthlyPln opłata brutto za miesiąc
     */
    public record CapacityTier(Integer fromKwh, Integer toKwh, double monthlyPln) {
    }

    public record Price(String tariffName, LocalDate validFrom, double marginalGrossPerKwh, double fixedGrossPerMonth) {
    }
}
