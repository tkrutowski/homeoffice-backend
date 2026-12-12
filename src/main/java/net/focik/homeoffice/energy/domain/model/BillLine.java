package net.focik.homeoffice.energy.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.javamoney.moneta.Money;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Pozycja rachunku, np. „Opłata zmienna sieciowa”, 11.11.2026, 456 kWh × 0,2456 = 111,99 zł netto. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BillLine {
    private Integer id;
    private EnergyCategory category;
    private String name;
    private TariffZone zone;
    /** Data podokresu (Enea dzieli okres przy odczycie albo zmianie cen); może być {@code null}. */
    private LocalDate lineDate;
    private BillingUnit unit;
    private BigDecimal quantity;
    private Money unitPriceNet;
    private Money netAmount;
    private BigDecimal vatRate;
    private Integer sortOrder;
}
