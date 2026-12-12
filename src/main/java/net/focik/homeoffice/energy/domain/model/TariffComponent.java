package net.focik.homeoffice.energy.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.javamoney.moneta.Money;

import java.math.BigDecimal;

/** Składnik cennika, np. „Opłata zmienna sieciowa” 0,2456 zł/kWh netto, VAT 23%. */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class TariffComponent {
    private Integer id;
    private String name;
    private EnergyCategory category;
    private BillingUnit billing;
    private TariffZone zone;
    /** Cena netto za kWh albo za miesiąc (4 miejsca po przecinku). */
    private Money netPrice;
    /** Stawka VAT w procentach, np. 23. */
    private BigDecimal vatRate;
    private String note;
    private Integer sortOrder;
}
