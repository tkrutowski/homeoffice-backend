package net.focik.homeoffice.energy.api.dto;

import java.time.LocalDateTime;

/** Fizyczne urządzenie Shelly (tylko do odczytu - wypełnia je backend z odpowiedzi urządzenia). */
public record PowerMeterDto(Integer id, String shellyId, String model, String app, Integer gen, String mac,
                            String ip, String firmware, LocalDateTime lastSeenAt) {
}
