package net.focik.homeoffice.energy.domain.service;

import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.config.JobHeartbeat;
import net.focik.homeoffice.energy.domain.model.DiscoveredMeter;
import net.focik.homeoffice.energy.domain.model.HourlyEnergy;
import net.focik.homeoffice.energy.domain.model.MeterChannel;
import net.focik.homeoffice.energy.domain.model.MeterStatus;
import net.focik.homeoffice.energy.domain.model.PowerMeter;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterNetworkPort;
import net.focik.homeoffice.energy.domain.port.secondary.MeterReadingRepository;
import net.focik.homeoffice.energy.domain.port.secondary.PowerMeterRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Kolektor historii zużycia. Co kilka minut czyta narastający licznik {@code aenergy.total} każdego aktywnego
 * kanału i różnicę od poprzedniego odczytu rozkłada na godziny ({@code energy_hourly}).
 * <ul>
 *   <li>Przerwa w odczytach (Synology wyłączone w nocy, awaria) nie gubi energii - licznik w urządzeniu liczy dalej,
 *       więc pierwsza różnica po przerwie obejmuje cały jej czas; rozkładamy ją równo na godziny przerwy
 *       i oznaczamy {@code estimated}.</li>
 *   <li>Spadek licznika = zerowanie (dokumentacja Shelly nie gwarantuje, że licznik przeżywa restart):
 *       liczymy energię od zera (to, co zużyto przed zerowaniem, przepada) i oznaczamy {@code estimated}.</li>
 *   <li>Różnica niemożliwa fizycznie (więcej niż {@link #MAX_CHANNEL_POWER_W} przez cały odcinek) - to nie zużycie,
 *       tylko np. podmienione urządzenie; ustawiamy nowy punkt odniesienia bez liczenia energii.</li>
 *   <li>Urządzenie nie odpowiada albo pod adresem jest inne (inny MAC): najwyżej co
 *       {@code energy.collector.rescan-interval-minutes} skanujemy sieć i szukamy go po ID - stały IP nie jest potrzebny.</li>
 * </ul>
 * Włączany flagą {@code energy.collector.enabled} tylko na instancji w sieci domowej (Synology): baza jest wspólna,
 * więc dwa kolektory policzyłyby energię podwójnie.
 */
@Slf4j
@Service
public class EnergyCollectorService {

    static final double MAX_CHANNEL_POWER_W = 4_500;
    /** Odcinek dłuższy niż to (sekundy) to przerwa - energia rozłożona jest szacunkiem. */
    static final long GAP_SECONDS = 15 * 60;

    private final MeterChannelRepository meterChannelRepository;
    private final PowerMeterRepository powerMeterRepository;
    private final MeterReadingRepository meterReadingRepository;
    private final MeterNetworkPort meterNetworkPort;
    private final JobHeartbeat jobHeartbeat;
    private final boolean enabled;
    private final String scanCidr;
    private final long rescanIntervalSeconds;
    private final Clock clock;
    /** Czas ostatniego skanu sieci w poszukiwaniu urządzeń; {@code null} = jeszcze nie było. */
    private Long lastRescanEpoch;

    @Autowired
    public EnergyCollectorService(MeterChannelRepository meterChannelRepository,
                                  PowerMeterRepository powerMeterRepository,
                                  MeterReadingRepository meterReadingRepository,
                                  MeterNetworkPort meterNetworkPort,
                                  JobHeartbeat jobHeartbeat,
                                  @Value("${energy.collector.enabled:false}") boolean enabled,
                                  @Value("${energy.shelly.scan-cidr:192.168.1.0/24}") String scanCidr,
                                  @Value("${energy.collector.rescan-interval-minutes:30}") long rescanIntervalMinutes) {
        this(meterChannelRepository, powerMeterRepository, meterReadingRepository, meterNetworkPort, jobHeartbeat,
                enabled, scanCidr, rescanIntervalMinutes, Clock.systemUTC());
    }

    EnergyCollectorService(MeterChannelRepository meterChannelRepository,
                           PowerMeterRepository powerMeterRepository,
                           MeterReadingRepository meterReadingRepository,
                           MeterNetworkPort meterNetworkPort,
                           JobHeartbeat jobHeartbeat,
                           boolean enabled,
                           String scanCidr,
                           long rescanIntervalMinutes,
                           Clock clock) {
        this.meterChannelRepository = meterChannelRepository;
        this.powerMeterRepository = powerMeterRepository;
        this.meterReadingRepository = meterReadingRepository;
        this.meterNetworkPort = meterNetworkPort;
        this.jobHeartbeat = jobHeartbeat;
        this.enabled = enabled;
        this.scanCidr = scanCidr;
        this.rescanIntervalSeconds = rescanIntervalMinutes * 60;
        this.clock = clock;
        log.info("Energy collector {}", enabled ? "ENABLED" : "disabled (energy.collector.enabled=false)");
    }

    @Scheduled(fixedDelayString = "${energy.collector.interval-ms:300000}",
            initialDelayString = "${energy.collector.initial-delay-ms:60000}")
    public void scheduledCollect() {
        if (!enabled) {
            return;
        }
        try {
            collect();
            jobHeartbeat.ran("energy_collector");
        } catch (Exception e) {
            log.error("Energy collector failed", e);
        }
    }

    /** Jeden przebieg: wszystkie aktywne kanały, pogrupowane po urządzeniu Shelly (jedno zapytanie na urządzenie). */
    void collect() {
        long now = clock.instant().getEpochSecond();
        Map<Integer, List<MeterChannel>> byMeter = meterChannelRepository.findAll().stream()
                .filter(MeterChannel::isActive)
                .collect(Collectors.groupingBy(c -> c.getPowerMeter().getId(), LinkedHashMap::new, Collectors.toList()));
        if (byMeter.isEmpty()) {
            return;
        }

        List<List<MeterChannel>> missing = new ArrayList<>();
        int read = 0;
        for (List<MeterChannel> channels : byMeter.values()) {
            PowerMeter meter = channels.getFirst().getPowerMeter();
            Optional<MeterStatus> status = readSameDevice(meter, meter.getIp());
            if (status.isPresent()) {
                process(meter, channels, status.get(), now);
                read++;
            } else {
                missing.add(channels);
            }
        }
        if (!missing.isEmpty()) {
            read += relocate(missing, now);
        }
        log.debug("Energy collector: read {} of {} Shelly devices", read, byMeter.size());
    }

    /** Stan spod adresu, o ile to nadal to samo urządzenie (MAC); inne urządzenie pod starym adresem = brak. */
    private Optional<MeterStatus> readSameDevice(PowerMeter meter, String ip) {
        return meterNetworkPort.readStatus(ip).filter(status -> status.mac() == null || meter.getMac() == null
                || status.mac().equalsIgnoreCase(meter.getMac()));
    }

    /** Szuka niedostępnych urządzeń po ID w całej sieci (najwyżej raz na {@code rescanIntervalSeconds}). */
    private int relocate(List<List<MeterChannel>> missing, long now) {
        if (lastRescanEpoch != null && now - lastRescanEpoch < rescanIntervalSeconds) {
            log.debug("Energy collector: {} Shelly device(s) not responding, next network scan later", missing.size());
            return 0;
        }
        lastRescanEpoch = now;
        Map<String, DiscoveredMeter> found = meterNetworkPort.probeAll(IpRange.hosts(scanCidr)).stream()
                .collect(Collectors.toMap(DiscoveredMeter::shellyId, Function.identity(), (a, b) -> a));
        int read = 0;
        for (List<MeterChannel> channels : missing) {
            PowerMeter meter = channels.getFirst().getPowerMeter();
            DiscoveredMeter discovered = found.get(meter.getShellyId());
            if (discovered == null) {
                log.warn("Shelly {} ({}) not found in {} - its energy will be counted when it is back",
                        meter.getShellyId(), meter.getModel(), scanCidr);
                continue;
            }
            log.info("Shelly {} ({}) changed address {} -> {}", meter.getShellyId(), meter.getModel(), meter.getIp(), discovered.ip());
            meter.setIp(discovered.ip());
            Optional<MeterStatus> status = readSameDevice(meter, discovered.ip());
            if (status.isPresent()) {
                process(meter, channels, status.get(), now);
                read++;
            } else {
                powerMeterRepository.save(meter);
            }
        }
        return read;
    }

    private void process(PowerMeter meter, List<MeterChannel> channels, MeterStatus status, long now) {
        for (MeterChannel channel : channels) {
            MeterStatus.ChannelReading reading = status.channels().get(channel.getComponent());
            if (reading == null || reading.energyTotalWh() == null) {
                log.warn("Shelly {} has no energy counter for {} ({})", meter.getShellyId(), channel.getComponent(), channel.getName());
                continue;
            }
            try {
                recordChannel(channel, reading.energyTotalWh(), now);
            } catch (Exception e) {
                log.error("Energy collector: channel {} ({}) not recorded", channel.getId(), channel.getName(), e);
            }
        }
        meter.setLastSeenAt(LocalDateTime.ofInstant(clock.instant(), ZoneId.of("Europe/Warsaw")));
        powerMeterRepository.save(meter);
    }

    void recordChannel(MeterChannel channel, double total, long now) {
        Double previous = channel.getLastEnergyTotalWh();
        Long previousAt = channel.getLastReadingEpoch();
        if (previous == null || previousAt == null) {
            meterReadingRepository.record(channel.getId(), total, now, List.of());
            return;
        }
        long elapsed = now - previousAt;
        if (elapsed <= 0) {
            return;
        }
        double energy = total - previous;
        boolean estimated = elapsed > GAP_SECONDS;
        if (energy < 0) {
            log.warn("Energy counter of channel {} ({}) dropped {} -> {} Wh - counted as a reset",
                    channel.getId(), channel.getName(), previous, total);
            energy = total;
            estimated = true;
        }
        double maxPossible = MAX_CHANNEL_POWER_W * elapsed / 3600.0;
        if (energy > maxPossible + 1) {
            log.warn("Energy of channel {} ({}) {} Wh in {} s is impossible (max {} Wh) - new baseline, nothing counted",
                    channel.getId(), channel.getName(), energy, elapsed, Math.round(maxPossible));
            meterReadingRepository.record(channel.getId(), total, now, List.of());
            return;
        }
        List<HourlyEnergy> hourly = EnergySplitter.split(channel.getId(), previousAt, now, energy, estimated);
        meterReadingRepository.record(channel.getId(), total, now, hourly);
        channel.setLastEnergyTotalWh(total);
        channel.setLastReadingEpoch(now);
    }
}
