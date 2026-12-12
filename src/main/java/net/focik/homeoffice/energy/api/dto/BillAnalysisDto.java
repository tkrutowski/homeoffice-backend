package net.focik.homeoffice.energy.api.dto;

import net.focik.homeoffice.energy.domain.model.BillCheck;
import net.focik.homeoffice.energy.domain.model.MeasuredComparison;

import java.util.List;

/**
 * Rachunek z kontrolą ({@code checks}: OK / WARNING / INFO) i porównaniem z pomiarami Shelly
 * ({@code comparison}, {@code null} = brak pomiarów w okresie). {@code notes} - uwagi z odczytu PDF (tylko import).
 */
public record BillAnalysisDto(BillDto bill, List<BillCheck> checks, MeasuredComparison comparison, List<String> notes) {
}
