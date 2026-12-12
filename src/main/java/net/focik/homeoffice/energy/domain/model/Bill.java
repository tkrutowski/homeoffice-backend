package net.focik.homeoffice.energy.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.javamoney.moneta.Money;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Rachunek (rozliczenie) za prąd - tylko do analizy; płatność obsługuje moduł Finanse (Opłaty).
 * Okres {@link #periodFrom}-{@link #periodTo} włącznie.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class Bill {
    private Integer id;
    private String number;
    private LocalDate periodFrom;
    private LocalDate periodTo;
    private String tariffName;
    private String ppe;
    private BigDecimal consumptionKwh;
    private Money netTotal;
    private Money vatTotal;
    private Money grossTotal;
    /** Akcyza zawarta w cenie energii (informacyjnie). */
    private Money exciseAmount;
    /** „Energia zużyta w roku …” - do progu opłaty mocowej. */
    private BigDecimal annualKwh;
    /** „Energia zużyta w analogicznym okresie poprzedniego roku”. */
    private BigDecimal priorPeriodKwh;
    /** Oryginał PDF w S3 (moduł plików {@code ENERGY_BILLS}). */
    private String fileUrl;
    private String note;
    @Builder.Default
    private List<BillReading> readings = new ArrayList<>();
    @Builder.Default
    private List<BillLine> lines = new ArrayList<>();
}
