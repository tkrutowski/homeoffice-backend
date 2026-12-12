package net.focik.homeoffice.energy.domain.service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.energy.domain.exception.EnergyLiveUnavailableException;
import net.focik.homeoffice.energy.domain.model.EnergyCycle;
import net.focik.homeoffice.energy.domain.model.HourlyEnergy;
import net.focik.homeoffice.energy.domain.model.LiveView;
import net.focik.homeoffice.energy.domain.model.LiveView.ChannelLive;
import net.focik.homeoffice.energy.domain.model.LiveView.EventType;
import net.focik.homeoffice.energy.domain.model.LiveView.LiveEvent;
import net.focik.homeoffice.energy.domain.model.LiveView.Sample;
import net.focik.homeoffice.energy.domain.model.LiveView.State;
import net.focik.homeoffice.energy.domain.model.MeterChannel;
import net.focik.homeoffice.energy.domain.model.MeterStatus;
import net.focik.homeoffice.energy.domain.model.PowerMeter;
import net.focik.homeoffice.energy.domain.port.primary.FindTariffUseCase;
import net.focik.homeoffice.energy.domain.port.primary.GetLivePowerUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.EnergyCycleRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterNetworkPort;
import net.focik.homeoffice.energy.domain.port.secondary.MeterReadingRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Widok na żywo: własny wątek odczytuje moc wszystkich aktywnych kanałów co 2 s, gdy ktoś ogląda stronę
 * (zapytanie w ostatniej minucie), a co 10 s w tle - to wystarcza do wykrywania cykli i zdarzeń.
 * Próbki z ostatnich 60 min i zdarzenia są w pamięci (restart = pusty bufor, {@code gap=true}); zakończone cykle
 * zapisujemy w bazie. Jeden odczyt urządzeń niezależnie od liczby otwartych kart - przeglądarka nigdy nie pyta
 * urządzeń Shelly bezpośrednio. Włączony tylko na instancji w sieci domowej ({@code energy.live.enabled}).
 */
@Slf4j
@Service
public class LivePowerService implements GetLivePowerUseCase {

    static final long WINDOW_MS = 60 * 60_000L;
    static final int MAX_SAMPLES = 2_000;
    static final int MAX_EVENTS = 200;
    static final int FIRST_CALL_EVENTS = 20;
    static final long VIEWER_TIMEOUT_MS = 60_000;
    static final long CACHE_REFRESH_MS = 60_000;
    static final int OFFLINE_AFTER_FAILURES = 3;
    static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");

    private final MeterChannelRepository meterChannelRepository;
    private final MeterReadingRepository meterReadingRepository;
    private final MeterNetworkPort meterNetworkPort;
    private final EnergyCycleRepository energyCycleRepository;
    private final FindTariffUseCase findTariffUseCase;
    private final String tariffName;
    private final boolean enabled;
    private final long fastIntervalMs;
    private final long slowIntervalMs;
    /** Cena z konfiguracji - gdy nie ma cennika obowiązującego dziś. */
    private final double fallbackPriceGrossPerKwh;
    private volatile double priceGrossPerKwh;
    private final double highPowerW;
    /** Cykl, który zużył mniej, nie jest cyklem (bez zdarzeń i zapisu). */
    private final double minCycleEnergyWh;
    private final Clock clock;

    private final Object lock = new Object();
    private final Deque<Sample> samples = new ArrayDeque<>();
    private final Deque<LiveEvent> events = new ArrayDeque<>();
    private final Map<Integer, ChannelLive> latest = new LinkedHashMap<>();
    private long seq;

    // Stan wątku odczytów (tylko ten wątek go zmienia).
    private final Map<Integer, CycleDetector> detectors = new HashMap<>();
    private final Map<Integer, Integer> failures = new HashMap<>();
    private final Set<Integer> offlineMeters = new HashSet<>();
    private final Set<Integer> highPower = new HashSet<>();
    private List<MeterChannel> channelCache = List.of();
    private Map<Integer, Double> todayHourlyWh = Map.of();
    private long cacheLoadedAt;
    private LocalDate cacheDay;
    private long lastPollAt;
    private volatile long lastViewerAt;
    private ScheduledExecutorService executor;

    @Autowired
    public LivePowerService(MeterChannelRepository meterChannelRepository,
                            MeterReadingRepository meterReadingRepository,
                            MeterNetworkPort meterNetworkPort,
                            EnergyCycleRepository energyCycleRepository,
                            FindTariffUseCase findTariffUseCase,
                            @Value("${energy.tariff.name:G11}") String tariffName,
                            @Value("${energy.live.enabled:false}") boolean enabled,
                            @Value("${energy.live.fast-interval-ms:2000}") long fastIntervalMs,
                            @Value("${energy.live.slow-interval-ms:10000}") long slowIntervalMs,
                            @Value("${energy.price.marginal-gross-per-kwh:0.9743}") double priceGrossPerKwh,
                            @Value("${energy.live.high-power-w:2000}") double highPowerW,
                            @Value("${energy.live.min-cycle-energy-wh:5}") double minCycleEnergyWh) {
        this(meterChannelRepository, meterReadingRepository, meterNetworkPort, energyCycleRepository, findTariffUseCase,
                tariffName, enabled, fastIntervalMs, slowIntervalMs, priceGrossPerKwh, highPowerW, minCycleEnergyWh,
                Clock.systemUTC());
    }

    LivePowerService(MeterChannelRepository meterChannelRepository,
                     MeterReadingRepository meterReadingRepository,
                     MeterNetworkPort meterNetworkPort,
                     EnergyCycleRepository energyCycleRepository,
                     FindTariffUseCase findTariffUseCase, String tariffName,
                     boolean enabled, long fastIntervalMs, long slowIntervalMs,
                     double priceGrossPerKwh, double highPowerW, double minCycleEnergyWh, Clock clock) {
        this.meterChannelRepository = meterChannelRepository;
        this.meterReadingRepository = meterReadingRepository;
        this.meterNetworkPort = meterNetworkPort;
        this.energyCycleRepository = energyCycleRepository;
        this.findTariffUseCase = findTariffUseCase;
        this.tariffName = tariffName;
        this.enabled = enabled;
        this.fastIntervalMs = fastIntervalMs;
        this.slowIntervalMs = slowIntervalMs;
        this.fallbackPriceGrossPerKwh = priceGrossPerKwh;
        this.priceGrossPerKwh = priceGrossPerKwh;
        this.highPowerW = highPowerW;
        this.minCycleEnergyWh = minCycleEnergyWh;
        this.clock = clock;
    }

    @PostConstruct
    void start() {
        log.info("Energy live view {}", enabled ? "ENABLED" : "disabled (energy.live.enabled=false)");
        if (!enabled) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "energy-live");
            t.setDaemon(true);
            return t;
        });
        executor.scheduleWithFixedDelay(this::tick, 10, 1, TimeUnit.SECONDS);
    }

    @PreDestroy
    void stop() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    /** Co sekundę: odczyt, jeśli minął odstęp (2 s przy oglądaniu, 10 s w tle). */
    void tick() {
        try {
            long now = clock.millis();
            if (now - lastPollAt < currentInterval(now) - 200) {
                return;
            }
            lastPollAt = now;
            poll(now);
        } catch (Exception e) {
            log.error("Energy live poll failed", e);
        }
    }

    private long currentInterval(long now) {
        return now - lastViewerAt < VIEWER_TIMEOUT_MS ? fastIntervalMs : slowIntervalMs;
    }

    void poll(long now) {
        refreshCache(now);
        List<MeterChannel> channels = channelCache.stream().filter(MeterChannel::isActive).toList();
        Map<Integer, PowerMeter> meters = new LinkedHashMap<>();
        channels.forEach(c -> meters.putIfAbsent(c.getPowerMeter().getId(), c.getPowerMeter()));
        Map<String, MeterStatus> statuses = channels.isEmpty() ? Map.of()
                : meterNetworkPort.readStatuses(meters.values().stream().map(PowerMeter::getIp).toList());

        List<EnergyCycle> finished = new ArrayList<>();
        synchronized (lock) {
            Map<Integer, MeterStatus> statusByMeter = new HashMap<>();
            for (PowerMeter meter : meters.values()) {
                MeterStatus status = statuses.get(meter.getIp());
                boolean sameDevice = status != null && (status.mac() == null || meter.getMac() == null
                        || status.mac().equalsIgnoreCase(meter.getMac()));
                if (sameDevice) {
                    statusByMeter.put(meter.getId(), status);
                }
                trackAvailability(meter, sameDevice, channels, now);
            }

            Map<Integer, Double> powers = new LinkedHashMap<>();
            Set<Integer> seen = new HashSet<>();
            for (MeterChannel channel : channels) {
                seen.add(channel.getId());
                MeterStatus status = statusByMeter.get(channel.getPowerMeter().getId());
                MeterStatus.ChannelReading reading = status == null ? null : status.channels().get(channel.getComponent());
                if (reading == null || reading.powerW() == null) {
                    ChannelLive previous = latest.get(channel.getId());
                    State state = offlineMeters.contains(channel.getPowerMeter().getId()) || previous == null ? State.OFFLINE : previous.state();
                    latest.put(channel.getId(), previous == null
                            ? new ChannelLive(channel.getId(), channel.getName(), channel.getIdRoom(), state, null, null, null, todayHourlyWh.getOrDefault(channel.getId(), 0.0), null, null)
                            : new ChannelLive(channel.getId(), channel.getName(), channel.getIdRoom(), state, previous.powerW(), previous.voltage(),
                            previous.current(), previous.todayWh(), previous.lastSeenAt(), previous.cycle()));
                    continue;
                }
                double power = reading.powerW();
                powers.put(channel.getId(), power);
                LiveView.RunningCycle running = trackCycle(channel, power, reading.energyTotalWh(), now, finished);
                trackHighPower(channel, power, now);
                latest.put(channel.getId(), new ChannelLive(channel.getId(), channel.getName(), channel.getIdRoom(),
                        state(channel, power), power, reading.voltage(), reading.current(),
                        todayWh(channel, reading.energyTotalWh()), now, running));
            }
            latest.keySet().retainAll(seen);
            addSample(new Sample(++seq, now, powers), now);
        }
        finished.forEach(this::saveCycle);
    }

    @Override
    public LiveView getLive(Long after) {
        if (!enabled) {
            throw new EnergyLiveUnavailableException("Widok na żywo działa tylko na serwerze w sieci domowej (Synology)");
        }
        long now = clock.millis();
        lastViewerAt = now;
        synchronized (lock) {
            boolean firstCall = after == null;
            long oldest = samples.isEmpty() ? seq + 1 : samples.peekFirst().seq();
            boolean gap = !firstCall && (after > seq || after < oldest - 1);
            long from = firstCall || gap ? Long.MIN_VALUE : after;

            List<Sample> newSamples = samples.stream().filter(s -> s.seq() > from).toList();
            List<LiveEvent> newEvents = firstCall || gap
                    ? events.stream().skip(Math.max(0, events.size() - FIRST_CALL_EVENTS)).toList()
                    : events.stream().filter(e -> e.seq() > after).toList();

            List<ChannelLive> channels = latest.values().stream()
                    .sorted((a, b) -> Double.compare(Objects.requireNonNullElse(b.powerW(), -1.0), Objects.requireNonNullElse(a.powerW(), -1.0)))
                    .toList();
            double housePower = channels.stream().filter(c -> c.state() != State.OFFLINE && c.powerW() != null).mapToDouble(ChannelLive::powerW).sum();
            double houseToday = channels.stream().mapToDouble(ChannelLive::todayWh).sum();
            Map<Integer, Double> byRoom = new LinkedHashMap<>();
            channels.stream().filter(c -> c.state() != State.OFFLINE && c.powerW() != null)
                    .forEach(c -> byRoom.merge(c.idRoom(), c.powerW(), Double::sum));
            List<LiveView.RoomPower> rooms = byRoom.entrySet().stream()
                    .map(e -> new LiveView.RoomPower(e.getKey(), round1(e.getValue()))).toList();

            return new LiveView("LOCAL", now, seq, gap, currentInterval(now),
                    new LiveView.House(round1(housePower), EnergySplitter.round(houseToday), cost(houseToday)),
                    rooms, channels, newSamples, newEvents);
        }
    }

    private LiveView.RunningCycle trackCycle(MeterChannel channel, double power, Double total, long now, List<EnergyCycle> finished) {
        if (!channel.isTrackCycles() || total == null) {
            detectors.remove(channel.getId());
            return null;
        }
        CycleDetector detector = detectors.computeIfAbsent(channel.getId(), id -> new CycleDetector(minCycleEnergyWh));
        int threshold = channel.getWorkingThresholdW() == null ? MeterChannelService.DEFAULT_WORKING_THRESHOLD_W : channel.getWorkingThresholdW();
        switch (detector.update(now, power, total, threshold)) {
            case CycleDetector.Started s -> addEvent(now, EventType.CYCLE_START, channel.getId(), channel.getName() + ": start cyklu");
            case CycleDetector.Ended e -> {
                finished.add(new EnergyCycle(null, channel.getId(), e.startedAt() / 1000, e.endedAt() / 1000, e.energyWh(), e.peakPowerW()));
                addEvent(now, EventType.CYCLE_END, channel.getId(), String.format("%s: koniec cyklu, %s, %s · %s",
                        channel.getName(), duration(e.endedAt() - e.startedAt()), formatEnergy(e.energyWh()), formatCost(cost(e.energyWh()))));
            }
            case CycleDetector.None n -> {
            }
        }
        double[] running = detector.running(total);
        return running == null ? null
                : new LiveView.RunningCycle((long) running[0], EnergySplitter.round(running[1]), cost(running[1]));
    }

    private void trackHighPower(MeterChannel channel, double power, long now) {
        if (power >= highPowerW) {
            if (highPower.add(channel.getId())) {
                addEvent(now, EventType.HIGH_POWER, channel.getId(), String.format("%s: %.2f kW", channel.getName(), power / 1000));
            }
        } else if (power < highPowerW * 0.8) {
            highPower.remove(channel.getId()); // histereza - bez zdarzenia przy każdym wahnięciu wokół progu
        }
    }

    private void trackAvailability(PowerMeter meter, boolean responded, List<MeterChannel> channels, long now) {
        String names = channels.stream().filter(c -> c.getPowerMeter().getId().equals(meter.getId()))
                .map(MeterChannel::getName).collect(Collectors.joining(", "));
        if (responded) {
            failures.remove(meter.getId());
            if (offlineMeters.remove(meter.getId())) {
                addEvent(now, EventType.ONLINE, null, names + ": znów odpowiada");
            }
            return;
        }
        int count = failures.merge(meter.getId(), 1, Integer::sum);
        if (count == OFFLINE_AFTER_FAILURES && offlineMeters.add(meter.getId())) {
            addEvent(now, EventType.OFFLINE, null, names + ": nie odpowiada (" + meter.getIp() + ")");
        }
    }

    private static State state(MeterChannel channel, double power) {
        int threshold = channel.getWorkingThresholdW() == null ? MeterChannelService.DEFAULT_WORKING_THRESHOLD_W : channel.getWorkingThresholdW();
        if (power >= threshold) {
            return State.WORKING;
        }
        return power > 0.5 ? State.STANDBY : State.OFF;
    }

    /**
     * Dziś = godziny dzisiejsze z bazy (kolektor) + przyrost licznika od ostatniego odczytu kolektora.
     * Obie wartości pochodzą z jednego odświeżenia pamięci podręcznej (najpierw godziny, potem kanały), więc przy
     * wyścigu z kolektorem najwyżej chwilowo zaniżamy, nigdy nie liczymy dwa razy.
     */
    private double todayWh(MeterChannel channel, Double total) {
        double today = todayHourlyWh.getOrDefault(channel.getId(), 0.0);
        if (total != null && channel.getLastEnergyTotalWh() != null && channel.getLastReadingEpoch() != null
                && channel.getLastReadingEpoch() >= startOfToday()) {
            today += Math.max(0, total - channel.getLastEnergyTotalWh());
        }
        return EnergySplitter.round(today);
    }

    private void refreshCache(long now) {
        LocalDate today = LocalDate.ofInstant(Instant.ofEpochMilli(now), ZONE);
        if (now - cacheLoadedAt < CACHE_REFRESH_MS && today.equals(cacheDay)) {
            return;
        }
        long from = today.atStartOfDay(ZONE).toEpochSecond();
        Map<Integer, Double> hourly = new HashMap<>();
        for (HourlyEnergy h : meterReadingRepository.findHourly(from, from + 26 * 3600)) {
            hourly.merge(h.idMeterChannel(), h.energyWh(), Double::sum);
        }
        todayHourlyWh = hourly;
        channelCache = meterChannelRepository.findAll();
        priceGrossPerKwh = findTariffUseCase.findValidAt(tariffName, today)
                .map(t -> t.marginalGrossPerKwh().getNumberStripped().doubleValue())
                .orElse(fallbackPriceGrossPerKwh);
        cacheLoadedAt = now;
        cacheDay = today;
    }

    private long startOfToday() {
        return cacheDay == null ? 0 : cacheDay.atStartOfDay(ZONE).toEpochSecond();
    }

    private void addSample(Sample sample, long now) {
        samples.addLast(sample);
        while (!samples.isEmpty() && (samples.size() > MAX_SAMPLES || now - samples.peekFirst().at() > WINDOW_MS)) {
            samples.removeFirst();
        }
    }

    private void addEvent(long now, EventType type, Integer idChannel, String message) {
        events.addLast(new LiveEvent(++seq, now, type, idChannel, message));
        while (events.size() > MAX_EVENTS) {
            events.removeFirst();
        }
        log.info("Energy event {}: {}", type, message);
    }

    private void saveCycle(EnergyCycle cycle) {
        try {
            energyCycleRepository.save(cycle);
        } catch (Exception e) {
            log.error("Energy cycle of channel {} not saved", cycle.idMeterChannel(), e);
        }
    }

    private double cost(double wh) {
        return Math.round(wh / 1000 * priceGrossPerKwh * 100) / 100.0;
    }

    /** Poniżej 1 kWh w Wh ("0,5 Wh", "72 Wh"), inaczej w kWh ("1,40 kWh"). */
    static String formatEnergy(double wh) {
        if (wh < 10) {
            return String.format("%.1f Wh", wh);
        }
        if (wh < 999.5) {
            return String.format("%.0f Wh", wh);
        }
        return String.format("%.2f kWh", wh / 1000);
    }

    /** Koszt zaokrąglony do zera, ale nie zerowy, jako "< 0,01 zł" zamiast mylącego "0,00 zł". */
    static String formatCost(double pln) {
        return pln < 0.01 ? String.format("< %.2f zł", 0.01) : String.format("%.2f zł", pln);
    }

    private static double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private static String duration(long ms) {
        long minutes = Math.round(ms / 60_000.0);
        return minutes >= 60 ? minutes / 60 + " h " + minutes % 60 + " min" : minutes + " min";
    }
}
