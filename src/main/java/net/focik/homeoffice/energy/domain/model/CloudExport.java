package net.focik.homeoffice.energy.domain.model;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Odczytany eksport CSV z panelu Shelly Cloud.
 *
 * @param stepMinutes odstęp między punktami serii (60 = godzinowy, 1440 = dzienny, więcej = miesięczny)
 * @param rooms       zużycie pokoi: nazwa pokoju z panelu -> (początek okresu w czasie polskim -> Wh);
 *                    punkty {@code N/A} są pominięte
 */
public record CloudExport(int stepMinutes, Map<String, Map<LocalDateTime, Double>> rooms) {
}
