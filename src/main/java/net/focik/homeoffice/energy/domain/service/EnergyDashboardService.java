package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.domain.model.EnergyDashboard.*;
import net.focik.homeoffice.energy.domain.port.primary.FindBillUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindConsumptionUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindMeterReadingUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindTariffUseCase;
import net.focik.homeoffice.energy.domain.port.primary.GetEnergyDashboardUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Pulpit. Okres rozliczeniowy wynika z ostatniego rachunku (następny dzień po jego końcu, ta sama długość - Enea
 * rozlicza co 2 miesiące); bez rachunków - bieżący miesiąc. Zużycie całego mieszkania do teraz: z licznika (ostatni
 * odczyt) + pomiary Shelly po odczycie przeskalowane przez pokrycie; bez odczytu - pomiary / pokrycie z ostatniego
 * rachunku. Koszty brutto wg cennika obowiązującego dziś (za kWh + opłaty stałe proporcjonalnie do dni).
 */
@Service
public class EnergyDashboardService implements GetEnergyDashboardUseCase {

    static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");
    private static final double DAYS_PER_MONTH = 365.25 / 12;
    private static final int BASE_LOAD_DAYS = 7;
    private static final int TOP_CHANNELS = 6;
    /** VAT opłaty mocowej (jak całej dystrybucji). */
    private static final double VAT = 1.23;

    private final FindBillUseCase findBillUseCase;
    private final FindTariffUseCase findTariffUseCase;
    private final FindConsumptionUseCase findConsumptionUseCase;
    private final FindMeterReadingUseCase findMeterReadingUseCase;
    private final MeterChannelRepository meterChannelRepository;
    private final String tariffName;
    private final double fallbackPrice;
    private final List<Integer> capacityThresholds;
    private final List<Double> capacityMonthlyNet;
    private final Clock clock;

    @Autowired
    public EnergyDashboardService(FindBillUseCase findBillUseCase, FindTariffUseCase findTariffUseCase,
                                  FindConsumptionUseCase findConsumptionUseCase, FindMeterReadingUseCase findMeterReadingUseCase,
                                  MeterChannelRepository meterChannelRepository,
                                  @Value("${energy.tariff.name:G11}") String tariffName,
                                  @Value("${energy.price.marginal-gross-per-kwh:0.9743}") double fallbackPrice,
                                  @Value("${energy.capacity-fee.thresholds-kwh:500,1200,2800}") List<Integer> capacityThresholds,
                                  @Value("${energy.capacity-fee.monthly-net:4.29,10.31,17.18,24.05}") List<Double> capacityMonthlyNet) {
        this(findBillUseCase, findTariffUseCase, findConsumptionUseCase, findMeterReadingUseCase, meterChannelRepository,
                tariffName, fallbackPrice, capacityThresholds, capacityMonthlyNet, Clock.system(ZONE));
    }

    EnergyDashboardService(FindBillUseCase findBillUseCase, FindTariffUseCase findTariffUseCase,
                           FindConsumptionUseCase findConsumptionUseCase, FindMeterReadingUseCase findMeterReadingUseCase,
                           MeterChannelRepository meterChannelRepository, String tariffName, double fallbackPrice,
                           List<Integer> capacityThresholds, List<Double> capacityMonthlyNet, Clock clock) {
        this.findBillUseCase = findBillUseCase;
        this.findTariffUseCase = findTariffUseCase;
        this.findConsumptionUseCase = findConsumptionUseCase;
        this.findMeterReadingUseCase = findMeterReadingUseCase;
        this.meterChannelRepository = meterChannelRepository;
        this.tariffName = tariffName;
        this.fallbackPrice = fallbackPrice;
        this.capacityThresholds = capacityThresholds;
        this.capacityMonthlyNet = capacityMonthlyNet;
        if (capacityMonthlyNet.size() != capacityThresholds.size() + 1) {
            throw new IllegalStateException("energy.capacity-fee.monthly-net musi mieć o jedną wartość więcej niż thresholds-kwh");
        }
        this.clock = clock;
    }

    @Override
    public EnergyDashboard getDashboard() {
        Instant nowInstant = clock.instant();
        long now = nowInstant.getEpochSecond();
        LocalDate today = LocalDate.ofInstant(nowInstant, ZONE);
        List<Bill> bills = findBillUseCase.findAllBills();
        Bill lastBill = bills.stream().max(Comparator.comparing(Bill::getPeriodTo)).orElse(null);

        Period period = period(lastBill, today);
        long periodStart = period.from().atStartOfDay(ZONE).toEpochSecond();
        double elapsedDays = Math.max((now - periodStart) / 86_400.0, 1 / 24.0);

        Price price = price(today);
        Consumption consumption = consumption(period, periodStart, now, lastBill);
        double dailyKwh = consumption.estimatedKwh() / elapsedDays;
        double forecastKwh = dailyKwh * period.days();
        Forecast forecast = new Forecast(round1(forecastKwh),
                money(forecastKwh * price.marginalGrossPerKwh() + price.fixedGrossPerMonth() * period.days() / DAYS_PER_MONTH),
                money(consumption.estimatedKwh() * price.marginalGrossPerKwh() + price.fixedGrossPerMonth() * elapsedDays / DAYS_PER_MONTH));

        List<RoomDailyConsumption> roomDays = findConsumptionUseCase.findRoomDaily(period.from(), today);
        Map<Integer, Double> byRoom = new LinkedHashMap<>();
        roomDays.forEach(d -> byRoom.merge(d.idRoom(), d.energyWh() / 1000, Double::sum));
        List<RoomShare> rooms = byRoom.entrySet().stream()
                .sorted(Map.Entry.<Integer, Double>comparingByValue().reversed())
                .map(e -> new RoomShare(e.getKey(), round1(e.getValue()))).toList();
        Double unmeasured = consumption.coveragePercent() == null ? null
                : round1(Math.max(0, consumption.estimatedKwh() - consumption.measuredKwh()));

        return new EnergyDashboard(today, period, consumption, forecast, lastYearKwh(bills, period), rooms, unmeasured,
                topChannels(period.from(), today, price), baseLoad(today, price), capacityFee(lastBill, bills, today, dailyKwh), price);
    }

    static Period period(Bill lastBill, LocalDate today) {
        if (lastBill == null) {
            LocalDate from = today.withDayOfMonth(1);
            return new Period(from, today.withDayOfMonth(today.lengthOfMonth()), today.getDayOfMonth(), today.lengthOfMonth(), null);
        }
        int length = (int) ChronoUnit.DAYS.between(lastBill.getPeriodFrom(), lastBill.getPeriodTo()) + 1;
        LocalDate from = lastBill.getPeriodTo().plusDays(1);
        while (today.isAfter(from.plusDays(length - 1))) {
            from = from.plusDays(length); // rachunku za kolejny okres jeszcze nie ma - przesuwamy się do okresu z dniem dzisiejszym
        }
        LocalDate to = from.plusDays(length - 1);
        int day = (int) ChronoUnit.DAYS.between(from, today) + 1;
        return new Period(from, to, Math.max(day, 1), length, lastBill.getId());
    }

    private Consumption consumption(Period period, long periodStart, long now, Bill lastBill) {
        MeasuredEnergy measuredNow = findConsumptionUseCase.measuredBetween(periodStart, now);
        List<MeterReadingRow> readings = findMeterReadingUseCase.findReadings(period.from().minusDays(1), LocalDate.ofInstant(Instant.ofEpochSecond(now), ZONE));
        Optional<MeterReadingRow> start = readings.stream().filter(r -> r.readingDate().equals(period.from().minusDays(1)) && r.readingTime() == null).findFirst();
        Optional<MeterReadingRow> latest = readings.stream().filter(r -> MeterReadingService.moment(r) > periodStart)
                .max(Comparator.comparingLong(MeterReadingService::moment));

        if (start.isPresent() && latest.isPresent()) {
            long readingAt = Math.min(MeterReadingService.moment(latest.get()), now);
            double meterKwh = latest.get().valueKwh().subtract(start.get().valueKwh()).doubleValue();
            MeasuredEnergy measuredToReading = findConsumptionUseCase.measuredBetween(periodStart, readingAt);
            Double coverage = measuredToReading.complete() && meterKwh > 0 ? measuredToReading.kwh() / meterKwh : null;
            double afterReading = Math.max(0, measuredNow.kwh() - measuredToReading.kwh());
            double estimated = meterKwh + (coverage != null && coverage > 0 ? afterReading / coverage : afterReading);
            return new Consumption(round1(meterKwh), latest.get().readingDate(), round1(measuredNow.kwh()), round1(estimated),
                    coverage == null ? null : round1(coverage * 100));
        }
        Double coverage = lastBillCoverage(lastBill);
        double estimated = coverage != null && coverage > 0 ? measuredNow.kwh() / coverage : measuredNow.kwh();
        return new Consumption(null, null, round1(measuredNow.kwh()), round1(estimated), coverage == null ? null : round1(coverage * 100));
    }

    /** Pokrycie pomiarem z ostatniego rachunku (pomiary w jego okresie / zużycie z rachunku), gdy pomiary są pełne. */
    private Double lastBillCoverage(Bill lastBill) {
        if (lastBill == null || lastBill.getConsumptionKwh() == null || lastBill.getConsumptionKwh().signum() <= 0) {
            return null;
        }
        long from = lastBill.getPeriodFrom().atStartOfDay(ZONE).toEpochSecond();
        long to = lastBill.getPeriodTo().plusDays(1).atStartOfDay(ZONE).toEpochSecond();
        MeasuredEnergy measured = findConsumptionUseCase.measuredBetween(from, to);
        return measured.complete() ? measured.kwh() / lastBill.getConsumptionKwh().doubleValue() : null;
    }

    private Price price(LocalDate today) {
        return findTariffUseCase.findValidAt(tariffName, today)
                .map(t -> new Price(t.tariff().getName(), t.tariff().getValidFrom(),
                        t.marginalGrossPerKwh().getNumberStripped().doubleValue(), t.fixedGrossPerMonth().getNumberStripped().doubleValue()))
                .orElse(new Price(null, null, fallbackPrice, 0));
    }

    /** Zużycie z rachunku za ten sam okres rok wcześniej, przeskalowane do długości okresu (gdy rachunek pokrywa go w ≥ 80%). */
    static Double lastYearKwh(List<Bill> bills, Period period) {
        LocalDate from = period.from().minusYears(1);
        LocalDate to = period.to().minusYears(1);
        double kwh = 0;
        long covered = 0;
        for (Bill bill : bills) {
            LocalDate overlapFrom = bill.getPeriodFrom().isAfter(from) ? bill.getPeriodFrom() : from;
            LocalDate overlapTo = bill.getPeriodTo().isBefore(to) ? bill.getPeriodTo() : to;
            if (overlapTo.isBefore(overlapFrom)) {
                continue;
            }
            long overlap = ChronoUnit.DAYS.between(overlapFrom, overlapTo) + 1;
            long billDays = ChronoUnit.DAYS.between(bill.getPeriodFrom(), bill.getPeriodTo()) + 1;
            kwh += bill.getConsumptionKwh().doubleValue() * overlap / billDays;
            covered += overlap;
        }
        if (covered < period.days() * 0.8) {
            return null;
        }
        return round1(kwh * period.days() / covered);
    }

    private List<TopChannel> topChannels(LocalDate from, LocalDate today, Price price) {
        Map<Integer, MeterChannel> channels = meterChannelRepository.findAll().stream()
                .collect(Collectors.toMap(MeterChannel::getId, Function.identity()));
        Map<Integer, Double> byChannel = new HashMap<>();
        findConsumptionUseCase.findConsumption(from, today, Granularity.DAY)
                .forEach(p -> byChannel.merge(p.idMeterChannel(), p.energyWh() / 1000, Double::sum));
        return byChannel.entrySet().stream()
                .filter(e -> channels.containsKey(e.getKey()))
                .sorted(Map.Entry.<Integer, Double>comparingByValue().reversed())
                .limit(TOP_CHANNELS)
                .map(e -> {
                    MeterChannel c = channels.get(e.getKey());
                    return new TopChannel(c.getId(), c.getName(), c.getIdRoom(), round1(e.getValue()), money(e.getValue() * price.marginalGrossPerKwh()));
                })
                .toList();
    }

    /** Mediana z ostatnich dni średniej mocy wszystkich kanałów w godzinach 1:00-5:00 (noc = tylko urządzenia stałe). */
    private BaseLoad baseLoad(LocalDate today, Price price) {
        LocalDate from = today.minusDays(BASE_LOAD_DAYS);
        Map<LocalDate, double[]> nights = new TreeMap<>();
        for (ConsumptionPoint p : findConsumptionUseCase.findConsumption(from, today.minusDays(1), Granularity.HOUR)) {
            int hour = p.periodStart().getHour();
            if (hour >= 1 && hour < 5) {
                double[] acc = nights.computeIfAbsent(p.periodStart().toLocalDate(), d -> new double[2]);
                acc[0] += p.energyWh();
            }
        }
        List<Double> watts = nights.values().stream().map(acc -> acc[0] / 4).filter(w -> w > 0).sorted().toList();
        if (watts.isEmpty()) {
            return null;
        }
        double median = watts.get(watts.size() / 2);
        double annualKwh = median * 8.766;
        return new BaseLoad(round1(median), Math.round(annualKwh), money(annualKwh * price.marginalGrossPerKwh()));
    }

    /**
     * Próg opłaty mocowej na ten rok wynika z zużycia z poprzedniego roku (rachunek: „Energia zużyta w roku …”).
     * Prognoza bieżącego roku: rachunki z tego roku (proporcjonalnie do dni), potem średnia dzienna bieżącego okresu,
     * przeskalowane na cały rok przez liczbę dni pokrytych danymi.
     */
    private CapacityFee capacityFee(Bill lastBill, List<Bill> bills, LocalDate today, double dailyKwh) {
        int year = today.getYear();
        LocalDate yearStart = LocalDate.of(year, 1, 1);
        double ytd = 0;
        long coveredDays = 0;
        LocalDate coveredTo = yearStart.minusDays(1);
        for (Bill bill : bills) {
            LocalDate from = bill.getPeriodFrom().isBefore(yearStart) ? yearStart : bill.getPeriodFrom();
            LocalDate to = bill.getPeriodTo().isAfter(today) ? today : bill.getPeriodTo();
            if (to.isBefore(from)) {
                continue;
            }
            long billDays = ChronoUnit.DAYS.between(bill.getPeriodFrom(), bill.getPeriodTo()) + 1;
            long overlap = ChronoUnit.DAYS.between(from, to) + 1;
            ytd += bill.getConsumptionKwh().doubleValue() * overlap / billDays;
            coveredDays += overlap;
            if (to.isAfter(coveredTo)) {
                coveredTo = to;
            }
        }
        long rest = Math.max(0, ChronoUnit.DAYS.between(coveredTo, today));
        ytd += rest * dailyKwh;
        coveredDays += rest;
        // Skalujemy przez dni z danymi, nie przez dzień roku - rachunki z początku roku mogą nie być wpisane.
        Double estimate = ytd > 0 && coveredDays > 0 ? (double) Math.round(ytd / coveredDays * today.lengthOfYear()) : null;
        Integer basisYear = lastBill == null || lastBill.getAnnualKwh() == null ? null : lastBill.getPeriodTo().getYear() - 1;
        Double basisKwh = lastBill == null || lastBill.getAnnualKwh() == null ? null : lastBill.getAnnualKwh().doubleValue();
        CapacityTier current = basisKwh == null ? null : tier(basisKwh);
        CapacityTier next = estimate == null ? null : tier(estimate);
        // Niższy próg liczymy od progu, w który wpada prognoza (to ona ustali opłatę na kolejny rok).
        Integer lowerThreshold = null;
        Double toLower = null;
        Double savings = null;
        double reference = estimate != null ? estimate : basisKwh == null ? -1 : basisKwh;
        int index = reference < 0 ? -1 : tierIndex(reference);
        if (index > 0) {
            lowerThreshold = capacityThresholds.get(index - 1);
            // Próg "od 500" obejmuje 500, a "powyżej 1200 do 2800" - już nie 1200: żeby zejść z najwyższych, trzeba ≤ granicy.
            toLower = (double) Math.max(0, Math.round(reference - lowerThreshold + (index - 1 == 0 ? 1 : 0)));
            savings = money((capacityMonthlyNet.get(index) - capacityMonthlyNet.get(index - 1)) * VAT * 12);
        }
        return new CapacityFee(basisYear, basisKwh, capacityThresholds, year, estimate, current, next, lowerThreshold, toLower, savings);
    }

    /** Progi: poniżej 500 / od 500 do 1200 / powyżej 1200 do 2800 / powyżej 2800 (taryfa Enea Operator). */
    int tierIndex(double kwh) {
        if (kwh < capacityThresholds.getFirst()) {
            return 0;
        }
        for (int i = 1; i < capacityThresholds.size(); i++) {
            if (kwh <= capacityThresholds.get(i)) {
                return i;
            }
        }
        return capacityThresholds.size();
    }

    private CapacityTier tier(double kwh) {
        int i = tierIndex(kwh);
        Integer from = i == 0 ? null : capacityThresholds.get(i - 1);
        Integer to = i == capacityThresholds.size() ? null : capacityThresholds.get(i);
        return new CapacityTier(from, to, money(capacityMonthlyNet.get(i) * VAT));
    }

    private static double round1(double value) {
        return BigDecimal.valueOf(value).setScale(1, java.math.RoundingMode.HALF_UP).doubleValue();
    }

    private static double money(double value) {
        return BigDecimal.valueOf(value).setScale(2, java.math.RoundingMode.HALF_UP).doubleValue();
    }
}
