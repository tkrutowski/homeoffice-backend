package net.focik.homeoffice.energy.infrastructure.dto;

import jakarta.persistence.*;
import lombok.*;
import net.focik.homeoffice.audit.AuditableEntity;

import java.math.BigDecimal;

@NoArgsConstructor
@AllArgsConstructor
@Builder
@Getter
@Setter
@ToString
@Entity
@Table(name = "energy_meter_channel")
public class MeterChannelDbDto extends AuditableEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "id_power_meter")
    private PowerMeterDbDto powerMeter;
    private String component;
    private String name;
    @Column(name = "id_room")
    private Integer idRoom;
    @Column(name = "id_device")
    private Integer idDevice;
    private boolean active;
    @Column(name = "working_threshold_w")
    private Integer workingThresholdW;
    @Column(name = "track_cycles")
    private boolean trackCycles;
    // Punkt odniesienia licznika: ustawiany przy dodaniu kanału, potem aktualizuje go tylko kolektor (JDBC).
    // updatable = false - zapis kanału z API (np. zmiana nazwy) nie może nadpisać świeższego odczytu kolektora,
    // bo kolejna różnica licznika policzyłaby tę samą energię drugi raz.
    @Column(name = "last_energy_total_wh", updatable = false)
    private BigDecimal lastEnergyTotalWh;
    @Column(name = "last_reading_epoch", updatable = false)
    private Long lastReadingEpoch;
}
