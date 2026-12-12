package net.focik.homeoffice.energy.infrastructure.dto;

import jakarta.persistence.*;
import lombok.*;
import net.focik.homeoffice.audit.AuditableEntity;

import java.time.LocalDateTime;

@NoArgsConstructor
@AllArgsConstructor
@Builder
@Getter
@Setter
@ToString
@Entity
@Table(name = "energy_power_meter")
public class PowerMeterDbDto extends AuditableEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "shelly_id")
    private String shellyId;
    private String model;
    private String app;
    private Integer gen;
    private String mac;
    private String ip;
    private String firmware;
    @Column(name = "last_seen_at")
    private LocalDateTime lastSeenAt;
}
