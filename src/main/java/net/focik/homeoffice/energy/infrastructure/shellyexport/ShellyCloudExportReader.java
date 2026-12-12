package net.focik.homeoffice.energy.infrastructure.shellyexport;

import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.CloudExport;
import net.focik.homeoffice.energy.domain.port.secondary.CloudExportReader;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Eksport CSV z panelu control.shelly.cloud (Energia → Historia → menu wykresu → Pobierz). To kilka sekcji w jednym
 * pliku; czytamy tylko "Pokoje na przestrzeni czasu":
 * <pre>
 * Pokoje na przestrzeni czasu
 * Łazienka
 *  Zużycie
 *  Czas, Wh
 *   11/11/2026 00:00 , 21053.2
 *   12/11/2026 00:00 , N/A
 *  Razem zwrócono
 *  ...
 * </pre>
 * Nazwa pokoju zaczyna się w pierwszej kolumnie, reszta jest wcięta; czas jest polski, format {@code dd/MM/yyyy HH:mm}.
 * Rozdzielczość zależy od długości okresu w panelu: 24 h → godziny, do ~30 dni → dni, dłużej → miesiące.
 */
@Component
public class ShellyCloudExportReader implements CloudExportReader {

    static final String ROOMS_SECTION = "Pokoje na przestrzeni czasu";
    private static final Pattern POINT = Pattern.compile("^\\s*(\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2})\\s*,\\s*(\\S+)\\s*$");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Override
    public CloudExport read(byte[] content) {
        String text = new String(content == null ? new byte[0] : content, StandardCharsets.UTF_8).replace("\uFEFF", "");
        Map<String, Map<LocalDateTime, Double>> rooms = new LinkedHashMap<>();
        boolean inRooms = false;
        String room = null;
        boolean consumption = false;
        double multiplier = 1;

        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.equals(ROOMS_SECTION)) {
                inRooms = true;
                continue;
            }
            if (!inRooms || trimmed.isEmpty()) {
                continue;
            }
            if (!Character.isWhitespace(line.charAt(0))) {
                if (trimmed.contains(",")) {
                    break; // nagłówek tabeli kolejnej sekcji ("Urządzenie,Pokój,...")
                }
                if (trimmed.equals("Najwięksi konsumenci")) {
                    break;
                }
                room = trimmed;
                consumption = false;
                continue;
            }
            Matcher point = POINT.matcher(line);
            if (point.matches()) {
                if (room != null && consumption && !point.group(2).equalsIgnoreCase("N/A")) {
                    rooms.computeIfAbsent(room, r -> new TreeMap<>())
                            .put(LocalDateTime.parse(point.group(1), TIME), parse(point.group(2)) * multiplier);
                }
                continue;
            }
            if (trimmed.equalsIgnoreCase("Zużycie")) {
                consumption = true;
            } else if (trimmed.toLowerCase().startsWith("czas,")) {
                multiplier = trimmed.toLowerCase().contains("kwh") ? 1000 : 1;
            } else {
                consumption = false; // "Razem zwrócono" i inne serie
            }
        }
        if (rooms.isEmpty()) {
            throw new EnergyNotValidException("To nie jest eksport historii z panelu Shelly albo nie ma w nim zużycia pokoi"
                    + " (sekcja „" + ROOMS_SECTION + "”)");
        }
        return new CloudExport(stepMinutes(rooms), rooms);
    }

    /** Najmniejszy odstęp między kolejnymi punktami dowolnej serii. */
    private static int stepMinutes(Map<String, Map<LocalDateTime, Double>> rooms) {
        long step = Long.MAX_VALUE;
        for (Map<LocalDateTime, Double> series : rooms.values()) {
            List<LocalDateTime> times = new ArrayList<>(series.keySet());
            for (int i = 1; i < times.size(); i++) {
                step = Math.min(step, Duration.between(times.get(i - 1), times.get(i)).toMinutes());
            }
        }
        return step == Long.MAX_VALUE ? 24 * 60 : (int) step;
    }

    private static double parse(String value) {
        try {
            return Double.parseDouble(value.replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new EnergyNotValidException("Niepoprawna wartość w eksporcie: " + value);
        }
    }
}
