package net.focik.homeoffice.energy.api.dto;

/**
 * Urządzenie pomiarowe (kanał Shelly). Przy {@code PUT} liczą się tylko {@code name}, {@code idRoom},
 * {@code idDevice}, {@code active} i {@code trackCycles} ({@code null} = bez zmian) oraz {@code workingThresholdW}
 * ({@code null} = domyślny); {@code component} i {@code powerMeter} są tylko do odczytu.
 */
public record MeterChannelDto(Integer id, String name, String component, Integer idRoom, Integer idDevice,
                              Boolean active, Integer workingThresholdW, Boolean trackCycles, PowerMeterDto powerMeter) {
}
