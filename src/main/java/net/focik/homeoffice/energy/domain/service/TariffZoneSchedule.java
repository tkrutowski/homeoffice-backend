package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.model.TariffZone;

import java.time.LocalDateTime;
import java.util.Set;

/**
 * Strefa taryfy w danej godzinie (czas polski), wg taryfy Enea Operator:
 * <ul>
 *   <li>G12w: szczyt (DAY) w dni robocze pon.-pt. 6:00-21:00; poza szczytem (NIGHT) dni robocze 21:00-6:00 i całe
 *       soboty, niedziele i święta;</li>
 *   <li>G12: strefa nocna = 10 h (8 h spośród 22-7 i 2 h spośród 13-17) - dokładne godziny ustala operator, więc są
 *       konfigurowalne ({@code energy.analytics.g12-night-hours}, domyślnie 13-15 i 22-6);</li>
 *   <li>pozostałe (G11) - całodobowa (ALL).</li>
 * </ul>
 */
final class TariffZoneSchedule {

    private final Set<Integer> g12NightHours;

    TariffZoneSchedule(Set<Integer> g12NightHours) {
        this.g12NightHours = g12NightHours;
    }

    TariffZone zone(String tariffName, LocalDateTime local) {
        String name = tariffName == null ? "" : tariffName.trim().toUpperCase();
        int hour = local.getHour();
        return switch (name) {
            case "G12W" -> PolishHolidays.isWeekendOrHoliday(local.toLocalDate()) || hour < 6 || hour >= 21
                    ? TariffZone.NIGHT : TariffZone.DAY;
            case "G12" -> g12NightHours.contains(hour) ? TariffZone.NIGHT : TariffZone.DAY;
            default -> TariffZone.ALL;
        };
    }
}
