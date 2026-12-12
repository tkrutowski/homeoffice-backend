package net.focik.homeoffice.energy.infrastructure.dto;

import jakarta.persistence.*;
import lombok.*;
import net.focik.homeoffice.energy.domain.model.TariffZone;

import java.math.BigDecimal;
import java.time.LocalDate;

@NoArgsConstructor
@AllArgsConstructor
@Builder
@Getter
@Setter
@Entity
@Table(name = "energy_bill_reading")
public class BillReadingDbDto {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "meter_number")
    private String meterNumber;
    @Enumerated(EnumType.STRING)
    private TariffZone zone;
    @Column(name = "reading_date")
    private LocalDate readingDate;
    @Column(name = "previous_kwh")
    private BigDecimal previousKwh;
    @Column(name = "current_kwh")
    private BigDecimal currentKwh;
    private BigDecimal multiplier;
    @Column(name = "quantity_kwh")
    private BigDecimal quantityKwh;
    @Column(name = "losses_kwh")
    private BigDecimal lossesKwh;
    private String method;
}
