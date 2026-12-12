package net.focik.homeoffice.energy.domain.model;

/**
 * Zużycie między dwoma kolejnymi odczytami licznika.
 *
 * @param usageKwh        różnica wskazań; ujemna = wymiana licznika albo błąd odczytu
 * @param measuredKwh     suma pomiarów Shelly w tym czasie
 * @param unmeasuredKwh   licznik − pomiary (płyta i obwody bez pomiaru); {@code null}, gdy pomiary nie obejmują całego odcinka
 * @param coveragePercent udział zmierzonego; {@code null} jak wyżej
 */
public record ReadingInterval(MeterReadingRow from, MeterReadingRow to, double days, double usageKwh, double kwhPerDay,
                              double measuredKwh, Double unmeasuredKwh, Double coveragePercent, boolean complete) {
}
