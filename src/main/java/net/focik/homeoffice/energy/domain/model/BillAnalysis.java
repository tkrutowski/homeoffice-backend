package net.focik.homeoffice.energy.domain.model;

import java.util.List;

/**
 * Rachunek z kontrolą i porównaniem z pomiarami.
 *
 * @param comparison {@code null}, gdy w okresie rachunku nie ma żadnych pomiarów
 * @param notes      uwagi z odczytu PDF przez model (tylko podgląd importu)
 */
public record BillAnalysis(Bill bill, List<BillCheck> checks, MeasuredComparison comparison, List<String> notes) {
}
