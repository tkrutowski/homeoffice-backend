package net.focik.homeoffice.energy.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Fizyczne urządzenie Shelly. Rozpoznawane po {@link #shellyId} (stałe, zbudowane z adresu MAC);
 * {@link #ip} to tylko ostatni znany adres w sieci lokalnej i może się zmienić (DHCP).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PowerMeter {
    private Integer id;
    private String shellyId;
    private String model;
    private String app;
    private Integer gen;
    private String mac;
    private String ip;
    private String firmware;
    private LocalDateTime lastSeenAt;
}
