package net.focik.homeoffice.energy.domain.model;

/**
 * Rachunek vs pomiary Shelly w okresie rachunku.
 *
 * @param measuredKwh   suma pomiarów (kolektor + import z chmury) z dni, które mają dane
 * @param unmeasuredKwh rachunek − pomiary (płyta i obwody bez pomiaru); {@code null}, gdy pomiary nie obejmują całego okresu
 * @param coveragePercent udział zmierzonego w zużyciu z rachunku; {@code null} jak wyżej
 */
public record MeasuredComparison(double measuredKwh, Double unmeasuredKwh, Double coveragePercent, int daysWithData, int days) {
}
