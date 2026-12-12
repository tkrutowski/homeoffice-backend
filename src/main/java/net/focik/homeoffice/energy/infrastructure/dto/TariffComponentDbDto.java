package net.focik.homeoffice.energy.infrastructure.dto;

import jakarta.persistence.*;
import lombok.*;
import net.focik.homeoffice.energy.domain.model.BillingUnit;
import net.focik.homeoffice.energy.domain.model.EnergyCategory;
import net.focik.homeoffice.energy.domain.model.TariffZone;

import java.math.BigDecimal;

@NoArgsConstructor
@AllArgsConstructor
@Builder
@Getter
@Setter
@Entity
@Table(name = "energy_tariff_component")
public class TariffComponentDbDto {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    private String name;
    @Enumerated(EnumType.STRING)
    private EnergyCategory category;
    @Enumerated(EnumType.STRING)
    private BillingUnit billing;
    @Enumerated(EnumType.STRING)
    private TariffZone zone;
    @Column(name = "net_price")
    private BigDecimal netPrice;
    @Column(name = "vat_rate")
    private BigDecimal vatRate;
    private String note;
    @Column(name = "sort_order")
    private Integer sortOrder;
}
