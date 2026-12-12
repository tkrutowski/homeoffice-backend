package net.focik.homeoffice.energy.domain.service;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.ConsumptionPoint;
import net.focik.homeoffice.energy.domain.model.Granularity;
import net.focik.homeoffice.energy.domain.model.HourlyEnergy;
import net.focik.homeoffice.energy.domain.model.MeasuredEnergy;
import net.focik.homeoffice.energy.domain.model.RoomDailyConsumption;
import net.focik.homeoffice.energy.domain.model.RoomDailyEnergy;
import net.focik.homeoffice.energy.domain.port.primary.FindConsumptionUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterReadingRepository;
import net.focik.homeoffice.energy.domain.port.secondary.RoomDailyImportRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Historia zużycia sumowana w czasie polskim w Javie (MySQL 5.7 na serwerze może nie znać stref czasowych). */
@Service
@RequiredArgsConstructor
public class ConsumptionService implements FindConsumptionUseCase {

    static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");

    static final int MAX_ROOM_DAILY_DAYS = 400;

    private final MeterReadingRepository meterReadingRepository;
    private final MeterChannelRepository meterChannelRepository;
    private final RoomDailyImportRepository roomDailyImportRepository;

    @Override
    public List<ConsumptionPoint> findConsumption(LocalDate from, LocalDate to, Granularity granularity) {
        return findConsumption(from, to, granularity, null);
    }

    @Override
    public List<ConsumptionPoint> findConsumption(LocalDate from, LocalDate to, Granularity granularity, Integer idMeterChannel) {
        if (from == null || to == null || granularity == null) {
            throw new EnergyNotValidException("Podaj zakres dat (from, to) i podział (granularity)");
        }
        if (to.isBefore(from)) {
            throw new EnergyNotValidException("Data końcowa jest przed początkową");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > granularity.maxDays()) {
            throw new EnergyNotValidException("Dla podziału " + granularity + " zakres może mieć najwyżej " + granularity.maxDays() + " dni");
        }
        long fromEpoch = from.atStartOfDay(ZONE).toEpochSecond();
        long toEpoch = to.plusDays(1).atStartOfDay(ZONE).toEpochSecond();

        Map<Key, double[]> sums = new TreeMap<>(Comparator.comparing(Key::periodStart).thenComparing(Key::idMeterChannel));
        List<HourlyEnergy> hourly = idMeterChannel == null
                ? meterReadingRepository.findHourly(fromEpoch, toEpoch)
                : meterReadingRepository.findHourly(fromEpoch, toEpoch, idMeterChannel);
        for (HourlyEnergy h : hourly) {
            Key key = new Key(h.idMeterChannel(), periodStart(h.hourStartEpoch(), granularity));
            double[] acc = sums.computeIfAbsent(key, k -> new double[2]);
            acc[0] += h.energyWh();
            if (h.estimated()) {
                acc[1] = 1;
            }
        }
        return sums.entrySet().stream()
                .map(e -> new ConsumptionPoint(e.getKey().idMeterChannel(), e.getKey().periodStart(),
                        EnergySplitter.round(e.getValue()[0]), e.getValue()[1] > 0))
                .toList();
    }

    @Override
    public List<RoomDailyConsumption> findRoomDaily(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw new EnergyNotValidException("Podaj zakres dat (from, to)");
        }
        if (to.isBefore(from)) {
            throw new EnergyNotValidException("Data końcowa jest przed początkową");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_ROOM_DAILY_DAYS) {
            throw new EnergyNotValidException("Zakres może mieć najwyżej " + MAX_ROOM_DAILY_DAYS + " dni");
        }
        // Dni przed pierwszym PEŁNYM dniem kolektora bierzemy z importu (gdy jest), od niego - z pomiarów.
        LocalDate cutover = meterReadingRepository.findFirstHourEpoch()
                .map(epoch -> {
                    LocalDateTime first = LocalDateTime.ofInstant(Instant.ofEpochSecond(epoch), ZONE);
                    return first.toLocalTime().equals(LocalTime.MIDNIGHT) ? first.toLocalDate() : first.toLocalDate().plusDays(1);
                })
                .orElse(LocalDate.MAX);

        Map<Integer, Integer> roomOfChannel = new HashMap<>();
        meterChannelRepository.findAll().forEach(c -> roomOfChannel.put(c.getId(), c.getIdRoom()));

        Map<RoomDay, RoomDailyConsumption> result = new HashMap<>();
        for (ConsumptionPoint point : findConsumption(from, to, Granularity.DAY)) {
            RoomDay key = new RoomDay(roomOfChannel.get(point.idMeterChannel()), point.periodStart().toLocalDate());
            result.merge(key, new RoomDailyConsumption(key.idRoom(), key.day(), point.energyWh(),
                            RoomDailyConsumption.Source.COLLECTOR, point.estimated()),
                    (a, b) -> new RoomDailyConsumption(a.idRoom(), a.day(), EnergySplitter.round(a.energyWh() + b.energyWh()),
                            a.source(), a.estimated() || b.estimated()));
        }
        for (RoomDailyEnergy imported : roomDailyImportRepository.find(from, to)) {
            if (imported.day().isBefore(cutover)) {
                result.put(new RoomDay(imported.idRoom(), imported.day()), new RoomDailyConsumption(imported.idRoom(),
                        imported.day(), imported.energyWh(), RoomDailyConsumption.Source.CLOUD_IMPORT, false));
            }
        }
        return result.values().stream()
                .sorted(Comparator.comparing(RoomDailyConsumption::day)
                        .thenComparing(RoomDailyConsumption::idRoom, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    @Override
    public MeasuredEnergy measuredBetween(long fromEpoch, long toEpoch) {
        if (toEpoch <= fromEpoch) {
            return new MeasuredEnergy(0, true);
        }
        LocalDateTime from = LocalDateTime.ofInstant(Instant.ofEpochSecond(fromEpoch), ZONE);
        LocalDateTime to = LocalDateTime.ofInstant(Instant.ofEpochSecond(toEpoch), ZONE);
        LocalDate firstFull = from.toLocalTime().equals(LocalTime.MIDNIGHT) ? from.toLocalDate() : from.toLocalDate().plusDays(1);
        LocalDate lastFull = to.toLocalDate().minusDays(1);

        double wh = 0;
        boolean complete = true;
        if (firstFull.isAfter(lastFull)) {
            // Cały odcinek w jednym (niepełnym) dniu - tylko godziny kolektora.
            double[] partial = hourlySum(fromEpoch, toEpoch);
            return new MeasuredEnergy(EnergySplitter.round(partial[0] / 1000), partial[1] > 0);
        }
        long fullDays = ChronoUnit.DAYS.between(firstFull, lastFull) + 1;
        if (fullDays > MAX_ROOM_DAILY_DAYS) {
            return new MeasuredEnergy(0, false);
        }
        List<RoomDailyConsumption> daily = findRoomDaily(firstFull, lastFull);
        wh += daily.stream().mapToDouble(RoomDailyConsumption::energyWh).sum();
        if (daily.stream().map(RoomDailyConsumption::day).distinct().count() < fullDays) {
            complete = false;
        }
        long firstFullStart = firstFull.atStartOfDay(ZONE).toEpochSecond();
        if (fromEpoch < firstFullStart) {
            double[] head = hourlySum(fromEpoch, firstFullStart);
            wh += head[0];
            complete &= head[1] > 0;
        }
        long lastFullEnd = lastFull.plusDays(1).atStartOfDay(ZONE).toEpochSecond();
        if (toEpoch > lastFullEnd) {
            double[] tail = hourlySum(lastFullEnd, toEpoch);
            wh += tail[0];
            complete &= tail[1] > 0;
        }
        return new MeasuredEnergy(EnergySplitter.round(wh / 1000), complete);
    }

    /** [suma Wh, liczba godzin z danymi] z godzin kolektora zaczynających się w [from, to). */
    private double[] hourlySum(long fromEpoch, long toEpoch) {
        long fromHour = Math.floorDiv(fromEpoch, EnergySplitter.HOUR) * EnergySplitter.HOUR;
        List<HourlyEnergy> hours = meterReadingRepository.findHourly(fromHour, toEpoch);
        return new double[]{hours.stream().mapToDouble(HourlyEnergy::energyWh).sum(),
                hours.stream().map(HourlyEnergy::hourStartEpoch).distinct().count()};
    }

    static LocalDateTime periodStart(long hourStartEpoch, Granularity granularity) {
        LocalDateTime local = LocalDateTime.ofInstant(Instant.ofEpochSecond(hourStartEpoch), ZONE);
        return switch (granularity) {
            case HOUR -> local.truncatedTo(ChronoUnit.HOURS);
            case DAY -> local.toLocalDate().atStartOfDay();
            case MONTH -> local.toLocalDate().withDayOfMonth(1).atStartOfDay();
        };
    }

    private record RoomDay(Integer idRoom, LocalDate day) {
    }

    private record Key(Integer idMeterChannel, LocalDateTime periodStart) {
    }
}
