package net.focik.homeoffice.energy.api.dto;

/** @param cidr np. {@code 192.168.1.0/24}; puste = zakres z konfiguracji ({@code energy.shelly.scan-cidr}) */
public record ScanRequest(String cidr) {
}
