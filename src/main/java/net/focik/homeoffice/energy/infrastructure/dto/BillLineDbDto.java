package net.focik.homeoffice.energy.infrastructure.dto;

import jakarta.persistence.*;
import lombok.*;
import net.focik.homeoffice.energy.domain.model.BillingUnit;
import net.focik.homeoffice.energy.domain.model.EnergyCategory;
import net.focik.homeoffice.energy.domain.model.TariffZone;

import java.math.BigDecimal;
import java.time.LocalDate;

@NoArgsConstructor
@AllArgsConstructor
@Builder
@Getter
@Setter
@Entity
@Table(name = "energy_bill_line")
public class BillLineDbDto {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Enumerated(EnumType.STRING)
    private EnergyCategory category;
    private String name;
    @Enumerated(EnumType.STRING)
    private TariffZone zone;
    @Column(name = "line_date")
    private LocalDate lineDate;
    @Enumerated(EnumType.STRING)
    private BillingUnit unit;
    private BigDecimal quantity;
    @Column(name = "unit_price_net")
    private BigDecimal unitPriceNet;
    @Column(name = "net_amount")
    private BigDecimal netAmount;
    @Column(name = "vat_rate")
    private BigDecimal vatRate;
    @Column(name = "sort_order")
    private Integer sortOrder;
}
