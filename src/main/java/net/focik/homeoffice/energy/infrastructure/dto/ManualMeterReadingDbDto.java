package net.focik.homeoffice.energy.infrastructure.dto;

import jakarta.persistence.*;
import lombok.*;
import net.focik.homeoffice.audit.AuditableEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

@NoArgsConstructor
@AllArgsConstructor
@Builder
@Getter
@Setter
@Entity
@Table(name = "energy_meter_reading")
public class ManualMeterReadingDbDto extends AuditableEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "reading_date")
    private LocalDate readingDate;
    @Column(name = "reading_time")
    private LocalTime readingTime;
    @Column(name = "value_kwh")
    private BigDecimal valueKwh;
    private String note;
}
