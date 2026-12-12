package net.focik.homeoffice.energy.domain.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.CloudExport;
import net.focik.homeoffice.energy.domain.model.HistoryImportResult;
import net.focik.homeoffice.energy.domain.model.Room;
import net.focik.homeoffice.energy.domain.model.RoomDailyEnergy;
import net.focik.homeoffice.energy.domain.port.primary.ImportEnergyHistoryUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.CloudExportReader;
import net.focik.homeoffice.energy.domain.port.secondary.RoomDailyImportRepository;
import net.focik.homeoffice.energy.domain.port.secondary.RoomRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Historia sprzed kolektora z eksportu panelu Shelly Cloud: zużycie pokoi sumowane do dni.
 * Pokoje dopasowujemy po nazwie (bez wielkości liter i polskich znaków); urządzeń eksport w czasie nie zawiera.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EnergyHistoryImportService implements ImportEnergyHistoryUseCase {

    static final int DAY_MINUTES = 24 * 60;

    private final CloudExportReader cloudExportReader;
    private final RoomRepository roomRepository;
    private final RoomDailyImportRepository roomDailyImportRepository;

    @Override
    public HistoryImportResult importCloudExport(byte[] content) {
        CloudExport export = cloudExportReader.read(content);
        if (export.stepMinutes() > DAY_MINUTES) {
            throw new EnergyNotValidException("Plik ma dane miesięczne - w panelu Shelly wybierz okres do 30 dni"
                    + " (dane dzienne) albo 24 h (godzinowe) i pobierz go ponownie");
        }
        Map<String, Room> roomsByName = roomRepository.findAll().stream()
                .collect(Collectors.toMap(r -> RoomService.normalize(r.getName()), Function.identity(), (a, b) -> a));

        List<RoomDailyEnergy> days = new ArrayList<>();
        List<String> matched = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        LocalDate from = null;
        LocalDate to = null;
        for (Map.Entry<String, Map<LocalDateTime, Double>> entry : export.rooms().entrySet()) {
            Room room = roomsByName.get(RoomService.normalize(entry.getKey()));
            if (room == null) {
                unknown.add(entry.getKey());
                continue;
            }
            matched.add(room.getName());
            Map<LocalDate, Double> daily = new TreeMap<>();
            entry.getValue().forEach((time, wh) -> daily.merge(time.toLocalDate(), wh, Double::sum));
            for (Map.Entry<LocalDate, Double> day : daily.entrySet()) {
                days.add(new RoomDailyEnergy(room.getId(), day.getKey(), EnergySplitter.round(day.getValue())));
                from = from == null || day.getKey().isBefore(from) ? day.getKey() : from;
                to = to == null || day.getKey().isAfter(to) ? day.getKey() : to;
            }
        }
        if (matched.isEmpty()) {
            throw new EnergyNotValidException("Żaden pokój z pliku (" + String.join(", ", unknown)
                    + ") nie pasuje do pokoi w module - dodaj pokoje o tych nazwach");
        }
        roomDailyImportRepository.saveKeepingMax(days);
        log.info("Imported Shelly Cloud export {}..{}: {} room-days, rooms {}, unknown {}", from, to, days.size(), matched, unknown);
        return new HistoryImportResult(from, to, days.size(), matched, unknown);
    }
}
