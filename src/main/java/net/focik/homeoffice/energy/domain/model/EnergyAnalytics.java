package net.focik.homeoffice.energy.domain.model;

import java.time.LocalDate;
import java.util.List;

/** Wyniki analiz (etap 6). Koszty brutto w zł (model do odczytu, liczby z 2 miejscami). */
public final class EnergyAnalytics {

    private EnergyAnalytics() {
    }

    /**
     * Mapa cieplna: średnia moc (W) wg dnia tygodnia (1 = poniedziałek) i godziny.
     *
     * @param estimatedShare udział energii z szacunku (przerwy w odczytach, np. noc bez Synology), 0-1
     */
    public record HeatmapCell(int dayOfWeek, int hour, double avgWatts, double estimatedShare) {
    }

    public record Heatmap(LocalDate from, LocalDate to, double maxWatts, List<HeatmapCell> cells) {
    }

    /**
     * Symulacja kosztu taryf na danych godzinowych.
     *
     * @param measuredKwh   zmierzone (Shelly) w okresie
     * @param scaleFactor   mnożnik do zużycia całego mieszkania (1 / pokrycie pomiarem); 1 = bez skalowania
     * @param results       od najtańszej
     * @param assumptions   założenia po polsku (np. niezmierzone ma taki sam rozkład w czasie)
     */
    public record TariffSimulation(LocalDate from, LocalDate to, double measuredKwh, double scaleFactor, double totalKwh,
                                   String currentTariff, List<TariffResult> results, List<String> assumptions) {
    }

    /**
     * @param cheapSharePercent udział zużycia w tańszej strefie ({@code null} dla taryfy całodobowej)
     * @param differencePln     względem obecnej taryfy (ujemna = taniej)
     */
    public record TariffResult(String tariff, LocalDate validFrom, Double cheapSharePercent, double energyCostPln,
                               double fixedCostPln, double totalCostPln, double differencePln) {
    }

    /** Mediana nocnej średniej mocy (1:00-5:00) w miesiącu. */
    public record BaseLoadMonth(LocalDate month, double watts, int nights) {
    }

    /**
     * @param trendPercent zmiana średniej energii cyklu względem poprzedniego okresu tej samej długości ({@code null} = brak danych)
     */
    public record CycleStats(Integer idMeterChannel, String name, int count, double avgKwh, double avgMinutes,
                             double avgCostPln, double totalKwh, Double trendPercent) {
    }

    /** Urządzenie, którego średnie dzienne zużycie wyraźnie się zmieniło. */
    public record ConsumptionChange(Integer idMeterChannel, String name, double recentKwhPerDay, double previousKwhPerDay,
                                    double changePercent) {
    }
}
