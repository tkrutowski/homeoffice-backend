package net.focik.homeoffice.energy.domain.service;

import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.DiscoveredChannel;
import net.focik.homeoffice.energy.domain.model.DiscoveredMeter;
import net.focik.homeoffice.energy.domain.model.MeterChannel;
import net.focik.homeoffice.energy.domain.model.PowerMeter;
import net.focik.homeoffice.energy.domain.port.primary.DiscoverMetersUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterNetworkPort;
import net.focik.homeoffice.energy.domain.port.secondary.PowerMeterRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Wyszukiwanie urządzeń Shelly w sieci lokalnej. Przy okazji aktualizuje ostatni znany adres
 * urządzeń już dodanych - stały adres IP nie jest potrzebny, urządzenie rozpoznajemy po ID.
 */
@Slf4j
@Service
public class MeterDiscoveryService implements DiscoverMetersUseCase {

    private final MeterNetworkPort meterNetworkPort;
    private final PowerMeterRepository powerMeterRepository;
    private final MeterChannelRepository meterChannelRepository;
    private final String defaultCidr;

    public MeterDiscoveryService(MeterNetworkPort meterNetworkPort,
                                 PowerMeterRepository powerMeterRepository,
                                 MeterChannelRepository meterChannelRepository,
                                 @Value("${energy.shelly.scan-cidr:192.168.1.0/24}") String defaultCidr) {
        this.meterNetworkPort = meterNetworkPort;
        this.powerMeterRepository = powerMeterRepository;
        this.meterChannelRepository = meterChannelRepository;
        this.defaultCidr = defaultCidr;
    }

    @Override
    public List<DiscoveredMeter> scan(String cidr) {
        String range = cidr == null || cidr.isBlank() ? defaultCidr : cidr.trim();
        List<String> hosts = IpRange.hosts(range);
        long start = System.currentTimeMillis();
        List<DiscoveredMeter> found = meterNetworkPort.probeAll(hosts);
        log.info("Scanned {} ({} addresses) in {} ms, found {} Shelly devices",
                range, hosts.size(), System.currentTimeMillis() - start, found.size());
        return markAdded(found).stream()
                .sorted(Comparator.comparingLong(m -> IpRange.sortKey(m.ip())))
                .toList();
    }

    @Override
    public DiscoveredMeter probe(String ip) {
        String address = IpRange.requirePrivateAddress(ip);
        DiscoveredMeter meter = meterNetworkPort.probe(address)
                .orElseThrow(() -> new EnergyNotValidException("Pod adresem " + address + " nie odpowiada urządzenie Shelly"));
        return markAdded(List.of(meter)).getFirst();
    }

    /** Oznacza urządzenia i kanały już dodane i odświeża ich ostatni znany adres. */
    private List<DiscoveredMeter> markAdded(List<DiscoveredMeter> found) {
        if (found.isEmpty()) {
            return found;
        }
        Map<String, PowerMeter> known = powerMeterRepository.findAll().stream()
                .collect(Collectors.toMap(PowerMeter::getShellyId, Function.identity(), (a, b) -> a));
        Map<Integer, List<MeterChannel>> channelsByMeter = meterChannelRepository.findAll().stream()
                .collect(Collectors.groupingBy(c -> c.getPowerMeter().getId()));

        return found.stream().map(meter -> {
            PowerMeter powerMeter = known.get(meter.shellyId());
            if (powerMeter == null) {
                return meter;
            }
            refreshAddress(powerMeter, meter);
            Map<String, Integer> added = channelsByMeter.getOrDefault(powerMeter.getId(), List.of()).stream()
                    .collect(Collectors.toMap(MeterChannel::getComponent, MeterChannel::getId, (a, b) -> a));
            List<DiscoveredChannel> channels = meter.channels().stream()
                    .map(ch -> ch.withIdMeterChannel(added.get(ch.component())))
                    .toList();
            return meter.withAdded(powerMeter.getId(), channels);
        }).toList();
    }

    private void refreshAddress(PowerMeter powerMeter, DiscoveredMeter meter) {
        if (!Objects.equals(powerMeter.getIp(), meter.ip())) {
            log.info("Shelly {} ({}) changed address {} -> {}", powerMeter.getShellyId(), powerMeter.getModel(), powerMeter.getIp(), meter.ip());
        }
        powerMeter.setIp(meter.ip());
        powerMeter.setFirmware(meter.firmware());
        powerMeter.setLastSeenAt(LocalDateTime.now());
        powerMeterRepository.save(powerMeter);
    }
}
