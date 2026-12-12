package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.domain.model.EnergyAnalytics.*;
import net.focik.homeoffice.energy.domain.port.primary.FindBillUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindConsumptionUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindMeterReadingUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindTariffUseCase;
import net.focik.homeoffice.energy.domain.port.primary.GetEnergyAnalyticsUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.EnergyCycleRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterReadingRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Analizy na danych godzinowych kolektora (etap 6). Wszystko liczone w Javie w czasie polskim
 * (MySQL 5.7 na serwerze może nie znać stref czasowych).
 */
@Service
public class EnergyAnalyticsService implements GetEnergyAnalyticsUseCase {

    static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");
    static final int MAX_DAYS = 400;
    private static final double DAYS_PER_MONTH = 365.25 / 12;
    private static final double MIN_KWH_PER_DAY = 0.2;
    private static final double MIN_CHANGE_PERCENT = 10;

    private final MeterReadingRepository meterReadingRepository;
    private final MeterChannelRepository meterChannelRepository;
    private final EnergyCycleRepository energyCycleRepository;
    private final FindTariffUseCase findTariffUseCase;
    private final FindMeterReadingUseCase findMeterReadingUseCase;
    private final FindBillUseCase findBillUseCase;
    private final FindConsumptionUseCase findConsumptionUseCase;
    private final TariffZoneSchedule schedule;
    private final List<String> compareTariffs;
    private final String currentTariff;
    private final double fallbackPrice;
    private final Clock clock;

    @Autowired
    public EnergyAnalyticsService(MeterReadingRepository meterReadingRepository, MeterChannelRepository meterChannelRepository,
                                  EnergyCycleRepository energyCycleRepository, FindTariffUseCase findTariffUseCase,
                                  FindMeterReadingUseCase findMeterReadingUseCase, FindBillUseCase findBillUseCase,
                                  FindConsumptionUseCase findConsumptionUseCase,
                                  @Value("${energy.analytics.g12-night-hours:13,14,22,23,0,1,2,3,4,5}") List<Integer> g12NightHours,
                                  @Value("${energy.analytics.compare-tariffs:G11,G12,G12w}") List<String> compareTariffs,
                                  @Value("${energy.tariff.name:G11}") String currentTariff,
                                  @Value("${energy.price.marginal-gross-per-kwh:0.9743}") double fallbackPrice) {
        this(meterReadingRepository, meterChannelRepository, energyCycleRepository, findTariffUseCase, findMeterReadingUseCase,
                findBillUseCase, findConsumptionUseCase, g12NightHours, compareTariffs, currentTariff, fallbackPrice, Clock.system(ZONE));
    }

    EnergyAnalyticsService(MeterReadingRepository meterReadingRepository, MeterChannelRepository meterChannelRepository,
                           EnergyCycleRepository energyCycleRepository, FindTariffUseCase findTariffUseCase,
                           FindMeterReadingUseCase findMeterReadingUseCase, FindBillUseCase findBillUseCase,
                           FindConsumptionUseCase findConsumptionUseCase, List<Integer> g12NightHours,
                           List<String> compareTariffs, String currentTariff, double fallbackPrice, Clock clock) {
        this.meterReadingRepository = meterReadingRepository;
        this.meterChannelRepository = meterChannelRepository;
        this.energyCycleRepository = energyCycleRepository;
        this.findTariffUseCase = findTariffUseCase;
        this.findMeterReadingUseCase = findMeterReadingUseCase;
        this.findBillUseCase = findBillUseCase;
        this.findConsumptionUseCase = findConsumptionUseCase;
        this.schedule = new TariffZoneSchedule(Set.copyOf(g12NightHours));
        this.compareTariffs = compareTariffs;
        this.currentTariff = currentTariff;
        this.fallbackPrice = fallbackPrice;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ mapa cieplna

    @Override
    public Heatmap heatmap(LocalDate from, LocalDate to, Integer idRoom, Integer idMeterChannel) {
        validateRange(from, to);
        Set<Integer> channels = selectedChannels(idRoom, idMeterChannel);
        double[][] wh = new double[7][24];
        double[][] estimatedWh = new double[7][24];
        Map<String, Set<LocalDate>> occurrences = new HashMap<>();
        for (HourlyEnergy h : hourly(from, to)) {
            if (channels != null && !channels.contains(h.idMeterChannel())) {
                continue;
            }
            LocalDateTime local = local(h.hourStartEpoch());
            int d = local.getDayOfWeek().getValue() - 1;
            int hour = local.getHour();
            wh[d][hour] += h.energyWh();
            if (h.estimated()) {
                estimatedWh[d][hour] += h.energyWh();
            }
            occurrences.computeIfAbsent(d + "|" + hour, k -> new HashSet<>()).add(local.toLocalDate());
        }
        List<HeatmapCell> cells = new ArrayList<>();
        double max = 0;
        for (int d = 0; d < 7; d++) {
            for (int hour = 0; hour < 24; hour++) {
                int days = occurrences.getOrDefault(d + "|" + hour, Set.of()).size();
                double avg = days == 0 ? 0 : wh[d][hour] / days; // Wh w godzinie = średnia moc w W
                max = Math.max(max, avg);
                cells.add(new HeatmapCell(d + 1, hour, round1(avg), wh[d][hour] > 0 ? round2(estimatedWh[d][hour] / wh[d][hour]) : 0));
            }
        }
        return new Heatmap(from, to, round1(max), cells);
    }

    // ------------------------------------------------------------------ symulacja taryf

    @Override
    public TariffSimulation simulateTariffs(LocalDate from, LocalDate to) {
        validateRange(from, to);
        Map<Long, Double> byHour = new TreeMap<>();
        for (HourlyEnergy h : hourly(from, to)) {
            byHour.merge(h.hourStartEpoch(), h.energyWh(), Double::sum);
        }
        double measuredKwh = byHour.values().stream().mapToDouble(Double::doubleValue).sum() / 1000;
        if (measuredKwh <= 0) {
            throw new EnergyNotValidException("Brak pomiarów godzinowych w okresie " + from + " – " + to);
        }
        Double coverage = coverage(from, to);
        double scale = coverage != null && coverage > 0.05 ? 1 / coverage : 1;
        double days = ChronoUnit.DAYS.between(from, to) + 1;

        List<String> assumptions = new ArrayList<>();
        assumptions.add(coverage == null
                ? "Brak danych o pokryciu pomiarem - liczone tylko zmierzone zużycie (bez płyty i obwodów bez pomiaru)"
                : String.format(Locale.forLanguageTag("pl-PL"), "Zużycie przeskalowane do całego mieszkania (pomiary to %.0f%% licznika); niezmierzona część ma taki sam rozkład w czasie", coverage * 100));
        assumptions.add("Strefy G12w wg Enea Operator: szczyt w dni robocze 6:00-21:00, reszta (w tym weekendy i święta) taniej");
        assumptions.add("Strefa nocna G12: godziny z konfiguracji (energy.analytics.g12-night-hours) - dokładne godziny ustala Enea Operator");
        assumptions.add("Opłaty stałe proporcjonalnie do liczby dni; ceny z cenników obowiązujących " + to);

        List<TariffResult> results = new ArrayList<>();
        for (String name : compareTariffs) {
            Optional<TariffSummary> summary = findTariffUseCase.findValidAt(name, to);
            if (summary.isEmpty()) {
                assumptions.add("Pominięto " + name + " - brak cennika obowiązującego " + to);
                continue;
            }
            Tariff tariff = summary.get().tariff();
            Map<TariffZone, Double> price = new EnumMap<>(TariffZone.class);
            for (TariffZone zone : TariffZone.values()) {
                price.put(zone, TariffService.kwhPrice(tariff, zone)[1].doubleValue());
            }
            double energyCost = 0;
            double cheapWh = 0;
            double totalWh = 0;
            boolean zoned = false;
            for (Map.Entry<Long, Double> e : byHour.entrySet()) {
                TariffZone zone = schedule.zone(name, local(e.getKey()));
                zoned |= zone != TariffZone.ALL;
                double kwh = e.getValue() / 1000 * scale;
                energyCost += kwh * price.get(zone);
                totalWh += e.getValue();
                if (zone == TariffZone.NIGHT) {
                    cheapWh += e.getValue();
                }
            }
            double fixed = summary.get().fixedGrossPerMonth().getNumberStripped().doubleValue() * days / DAYS_PER_MONTH;
            results.add(new TariffResult(tariff.getName(), tariff.getValidFrom(), zoned ? round1(cheapWh / totalWh * 100) : null,
                    round2(energyCost), round2(fixed), round2(energyCost + fixed), 0));
        }
        double currentTotal = results.stream().filter(r -> r.tariff().equalsIgnoreCase(currentTariff))
                .mapToDouble(TariffResult::totalCostPln).findFirst().orElse(Double.NaN);
        List<TariffResult> sorted = results.stream()
                .map(r -> new TariffResult(r.tariff(), r.validFrom(), r.cheapSharePercent(), r.energyCostPln(), r.fixedCostPln(),
                        r.totalCostPln(), Double.isNaN(currentTotal) ? 0 : round2(r.totalCostPln() - currentTotal)))
                .sorted(Comparator.comparingDouble(TariffResult::totalCostPln))
                .toList();
        return new TariffSimulation(from, to, round1(measuredKwh), round2(scale), round1(measuredKwh * scale), currentTariff, sorted, assumptions);
    }

    /**
     * Pokrycie pomiarem: z pełnych przedziałów między odczytami licznika nachodzących na okres (ważone zużyciem),
     * a bez nich - z ostatniego rachunku z pełnymi pomiarami.
     */
    Double coverage(LocalDate from, LocalDate to) {
        double measured = 0;
        double usage = 0;
        for (ReadingInterval interval : findMeterReadingUseCase.findIntervals(from.minusDays(90), to.plusDays(90))) {
            if (interval.complete() && interval.usageKwh() > 0) {
                measured += interval.measuredKwh();
                usage += interval.usageKwh();
            }
        }
        if (usage > 0) {
            return measured / usage;
        }
        return findBillUseCase.findAllBills().stream()
                .max(Comparator.comparing(Bill::getPeriodTo))
                .map(bill -> {
                    long start = bill.getPeriodFrom().atStartOfDay(ZONE).toEpochSecond();
                    long end = bill.getPeriodTo().plusDays(1).atStartOfDay(ZONE).toEpochSecond();
                    MeasuredEnergy m = findConsumptionUseCase.measuredBetween(start, end);
                    return m.complete() && bill.getConsumptionKwh().signum() > 0 ? m.kwh() / bill.getConsumptionKwh().doubleValue() : null;
                })
                .orElse(null);
    }

    // ------------------------------------------------------------------ zużycie bazowe

    @Override
    public List<BaseLoadMonth> baseLoadTrend(int months) {
        if (months < 1 || months > 24) {
            throw new EnergyNotValidException("Liczba miesięcy od 1 do 24");
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate from = today.withDayOfMonth(1).minusMonths(months - 1L);
        Map<LocalDate, Double> nightWh = new TreeMap<>();
        Map<LocalDate, Set<Integer>> nightHours = new HashMap<>();
        for (HourlyEnergy h : hourly(from, today.minusDays(1))) {
            LocalDateTime local = local(h.hourStartEpoch());
            if (local.getHour() >= 1 && local.getHour() < 5) {
                nightWh.merge(local.toLocalDate(), h.energyWh(), Double::sum);
                nightHours.computeIfAbsent(local.toLocalDate(), d -> new HashSet<>()).add(local.getHour());
            }
        }
        Map<LocalDate, List<Double>> byMonth = new TreeMap<>();
        nightWh.forEach((day, wh) -> {
            int hours = nightHours.get(day).size();
            if (hours == 4) { // tylko pełne noce
                byMonth.computeIfAbsent(day.withDayOfMonth(1), m -> new ArrayList<>()).add(wh / 4);
            }
        });
        return byMonth.entrySet().stream().map(e -> {
            List<Double> watts = e.getValue().stream().sorted().toList();
            return new BaseLoadMonth(e.getKey(), round1(watts.get(watts.size() / 2)), watts.size());
        }).toList();
    }

    // ------------------------------------------------------------------ cykle

    @Override
    public List<CycleStats> cycleStats(LocalDate from, LocalDate to) {
        validateRange(from, to);
        long length = ChronoUnit.DAYS.between(from, to) + 1;
        Map<Integer, List<EnergyCycle>> current = cycles(from, to);
        Map<Integer, List<EnergyCycle>> previous = cycles(from.minusDays(length), from.minusDays(1));
        Map<Integer, String> names = channelNames();
        double price = price(to);
        return current.entrySet().stream().map(e -> {
            List<EnergyCycle> list = e.getValue();
            double totalWh = list.stream().mapToDouble(EnergyCycle::energyWh).sum();
            double avgWh = totalWh / list.size();
            double avgMinutes = list.stream().mapToLong(c -> c.endedAtEpoch() - c.startedAtEpoch()).average().orElse(0) / 60;
            List<EnergyCycle> before = previous.getOrDefault(e.getKey(), List.of());
            Double trend = before.isEmpty() ? null
                    : round1((avgWh / before.stream().mapToDouble(EnergyCycle::energyWh).average().orElse(avgWh) - 1) * 100);
            return new CycleStats(e.getKey(), names.getOrDefault(e.getKey(), "#" + e.getKey()), list.size(), round2(avgWh / 1000),
                    round1(avgMinutes), round2(avgWh / 1000 * price), round2(totalWh / 1000), trend);
        }).sorted(Comparator.comparingDouble(CycleStats::totalKwh).reversed()).toList();
    }

    // ------------------------------------------------------------------ zmiany zużycia

    @Override
    public List<ConsumptionChange> consumptionChanges(int days) {
        if (days < 7 || days > 180) {
            throw new EnergyNotValidException("Okres od 7 do 180 dni");
        }
        LocalDate yesterday = LocalDate.now(clock).minusDays(1);
        LocalDate recentFrom = yesterday.minusDays(days - 1L);
        LocalDate previousFrom = recentFrom.minusDays(2L * days);
        Map<Integer, Map<LocalDate, Double>> daily = new HashMap<>();
        for (HourlyEnergy h : hourly(previousFrom, yesterday)) {
            daily.computeIfAbsent(h.idMeterChannel(), c -> new HashMap<>())
                    .merge(local(h.hourStartEpoch()).toLocalDate(), h.energyWh(), Double::sum);
        }
        Map<Integer, String> names = channelNames();
        List<ConsumptionChange> changes = new ArrayList<>();
        daily.forEach((channel, byDay) -> {
            double[] recent = window(byDay, recentFrom, yesterday);
            double[] previous = window(byDay, previousFrom, recentFrom.minusDays(1));
            // Wymagamy danych z ≥ 70% dni w obu oknach, żeby nowe albo długo wyłączone urządzenie nie dawało "zmian".
            if (recent[1] < days * 0.7 || previous[1] < 2 * days * 0.7) {
                return;
            }
            double recentPerDay = recent[0] / recent[1] / 1000;
            double previousPerDay = previous[0] / previous[1] / 1000;
            if (Math.max(recentPerDay, previousPerDay) < MIN_KWH_PER_DAY || previousPerDay <= 0) {
                return;
            }
            double change = (recentPerDay / previousPerDay - 1) * 100;
            if (Math.abs(change) >= MIN_CHANGE_PERCENT && names.containsKey(channel)) {
                changes.add(new ConsumptionChange(channel, names.get(channel), round2(recentPerDay), round2(previousPerDay), round1(change)));
            }
        });
        changes.sort(Comparator.comparingDouble((ConsumptionChange c) -> Math.abs(c.changePercent())).reversed());
        return changes;
    }

    // ------------------------------------------------------------------ pomocnicze

    private static double[] window(Map<LocalDate, Double> byDay, LocalDate from, LocalDate to) {
        double wh = 0;
        int days = 0;
        for (Map.Entry<LocalDate, Double> e : byDay.entrySet()) {
            if (!e.getKey().isBefore(from) && !e.getKey().isAfter(to)) {
                wh += e.getValue();
                days++;
            }
        }
        return new double[]{wh, days};
    }

    private List<HourlyEnergy> hourly(LocalDate from, LocalDate to) {
        return meterReadingRepository.findHourly(from.atStartOfDay(ZONE).toEpochSecond(), to.plusDays(1).atStartOfDay(ZONE).toEpochSecond());
    }

    private Map<Integer, List<EnergyCycle>> cycles(LocalDate from, LocalDate to) {
        return energyCycleRepository.find(from.atStartOfDay(ZONE).toEpochSecond(), to.plusDays(1).atStartOfDay(ZONE).toEpochSecond(), null)
                .stream().collect(Collectors.groupingBy(EnergyCycle::idMeterChannel));
    }

    private Map<Integer, String> channelNames() {
        return meterChannelRepository.findAll().stream().collect(Collectors.toMap(MeterChannel::getId, MeterChannel::getName, (a, b) -> a));
    }

    /** Kanały wybrane filtrem; {@code null} = wszystkie. */
    private Set<Integer> selectedChannels(Integer idRoom, Integer idMeterChannel) {
        if (idMeterChannel != null) {
            return Set.of(idMeterChannel);
        }
        if (idRoom != null) {
            return meterChannelRepository.findAll().stream().filter(c -> idRoom.equals(c.getIdRoom()))
                    .map(MeterChannel::getId).collect(Collectors.toSet());
        }
        return null;
    }

    private double price(LocalDate day) {
        return findTariffUseCase.findValidAt(currentTariff, day)
                .map(t -> t.marginalGrossPerKwh().getNumberStripped().doubleValue()).orElse(fallbackPrice);
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw new EnergyNotValidException("Podaj zakres dat (from, to)");
        }
        if (to.isBefore(from)) {
            throw new EnergyNotValidException("Data końcowa jest przed początkową");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
            throw new EnergyNotValidException("Zakres może mieć najwyżej " + MAX_DAYS + " dni");
        }
    }

    private static LocalDateTime local(long epoch) {
        return LocalDateTime.ofInstant(Instant.ofEpochSecond(epoch), ZONE);
    }

    private static double round1(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private static double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
