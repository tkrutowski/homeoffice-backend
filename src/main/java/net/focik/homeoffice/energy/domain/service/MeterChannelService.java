package net.focik.homeoffice.energy.domain.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.audit.AuditAction;
import net.focik.homeoffice.audit.AuditLog;
import net.focik.homeoffice.devices.domain.port.primary.FindDeviceUseCase;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.exception.MeterChannelAlreadyExistException;
import net.focik.homeoffice.energy.domain.exception.MeterChannelNotFoundException;
import net.focik.homeoffice.energy.domain.model.DiscoveredChannel;
import net.focik.homeoffice.energy.domain.model.DiscoveredMeter;
import net.focik.homeoffice.energy.domain.model.MeterChannel;
import net.focik.homeoffice.energy.domain.model.NewMeterDevice;
import net.focik.homeoffice.energy.domain.model.NewMeterDevice.NewChannel;
import net.focik.homeoffice.energy.domain.model.PowerMeter;
import net.focik.homeoffice.energy.domain.port.primary.DeleteMeterChannelUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindMeterChannelUseCase;
import net.focik.homeoffice.energy.domain.port.primary.SaveMeterChannelUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterNetworkPort;
import net.focik.homeoffice.energy.domain.port.secondary.PowerMeterRepository;
import net.focik.homeoffice.energy.domain.port.secondary.RoomRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MeterChannelService implements FindMeterChannelUseCase, SaveMeterChannelUseCase, DeleteMeterChannelUseCase {

    static final int DEFAULT_WORKING_THRESHOLD_W = 15;
    static final int MAX_WORKING_THRESHOLD_W = 10_000;
    static final int MAX_NAME_LENGTH = 100;

    private final MeterChannelRepository meterChannelRepository;
    private final PowerMeterRepository powerMeterRepository;
    private final RoomRepository roomRepository;
    private final MeterNetworkPort meterNetworkPort;
    private final FindDeviceUseCase findDeviceUseCase;

    @Override
    public MeterChannel findChannel(Integer id) {
        if (id == null) {
            throw new EnergyNotValidException("Brak id urządzenia pomiarowego");
        }
        return meterChannelRepository.findById(id)
                .orElseThrow(() -> new MeterChannelNotFoundException("Nie ma urządzenia pomiarowego o id " + id));
    }

    @Override
    public List<MeterChannel> findAllChannels() {
        return meterChannelRepository.findAll().stream()
                .sorted(Comparator.comparing((MeterChannel c) -> RoomService.normalize(c.getName()))
                        .thenComparing(MeterChannel::getId))
                .toList();
    }

    @Override
    @AuditLog(action = AuditAction.CREATE, entityType = "EnergyMeterChannel")
    public List<MeterChannel> addChannels(List<NewMeterDevice> devices) {
        if (devices == null || devices.isEmpty()) {
            throw new EnergyNotValidException("Wybierz co najmniej jedno urządzenie");
        }
        // Najpierw wszystko sprawdzamy (w tym odpytanie urządzeń), zapis dopiero na końcu.
        List<Prepared> prepared = new ArrayList<>();
        Set<String> seenShellyIds = new HashSet<>();
        for (NewMeterDevice device : devices) {
            prepared.add(prepare(device, seenShellyIds));
        }

        LocalDateTime now = LocalDateTime.now();
        List<MeterChannel> created = new ArrayList<>();
        for (Prepared p : prepared) {
            PowerMeter powerMeter = p.existing().orElseGet(() -> PowerMeter.builder().shellyId(p.meter().shellyId()).build());
            powerMeter.setModel(p.meter().model());
            powerMeter.setApp(p.meter().app());
            powerMeter.setGen(p.meter().gen());
            powerMeter.setMac(p.meter().mac());
            powerMeter.setIp(p.meter().ip());
            powerMeter.setFirmware(p.meter().firmware());
            powerMeter.setLastSeenAt(now);
            PowerMeter saved = powerMeterRepository.save(powerMeter);
            for (MeterChannel channel : p.channels()) {
                channel.setPowerMeter(saved);
                created.add(meterChannelRepository.save(channel));
            }
            log.info("Added {} channel(s) of Shelly {} ({}, {})", p.channels().size(), saved.getShellyId(), saved.getModel(), saved.getIp());
        }
        return created;
    }

    @Override
    @AuditLog(action = AuditAction.UPDATE, entityType = "EnergyMeterChannel")
    public MeterChannel updateChannel(MeterChannel channel) {
        MeterChannel existing = findChannel(channel == null ? null : channel.getId());
        MeterChannel updated = existing.toBuilder()
                .name(requireName(channel.getName()))
                .idRoom(requireRoom(channel.getIdRoom()))
                .idDevice(requireDevice(channel.getIdDevice()))
                .active(channel.isActive())
                .trackCycles(channel.isTrackCycles())
                .workingThresholdW(threshold(channel.getWorkingThresholdW()))
                .build();
        return meterChannelRepository.save(updated);
    }

    @Override
    @AuditLog(action = AuditAction.DELETE, entityType = "EnergyMeterChannel")
    public void deleteChannel(Integer id) {
        MeterChannel existing = findChannel(id);
        meterChannelRepository.delete(existing.getId());
        Integer idPowerMeter = existing.getPowerMeter().getId();
        if (meterChannelRepository.findByPowerMeterId(idPowerMeter).isEmpty()) {
            powerMeterRepository.delete(idPowerMeter);
        }
    }

    private Prepared prepare(NewMeterDevice device, Set<String> seenShellyIds) {
        if (device == null) {
            throw new EnergyNotValidException("Brak danych urządzenia");
        }
        String ip = IpRange.requirePrivateAddress(device.ip());
        if (device.channels() == null || device.channels().isEmpty()) {
            throw new EnergyNotValidException("Wybierz co najmniej jeden kanał urządzenia " + ip);
        }
        DiscoveredMeter meter = meterNetworkPort.probe(ip)
                .orElseThrow(() -> new EnergyNotValidException("Pod adresem " + ip + " nie odpowiada urządzenie Shelly"));
        requireSupported(meter);
        if (!seenShellyIds.add(meter.shellyId())) {
            throw new EnergyNotValidException("Urządzenie " + meter.shellyId() + " jest na liście dwa razy");
        }

        Optional<PowerMeter> existing = powerMeterRepository.findByShellyId(meter.shellyId());
        Set<String> addedComponents = existing
                .map(pm -> meterChannelRepository.findByPowerMeterId(pm.getId()).stream()
                        .map(MeterChannel::getComponent)
                        .collect(Collectors.toSet()))
                .orElse(Set.of());

        Set<String> seenComponents = new HashSet<>();
        List<MeterChannel> channels = new ArrayList<>();
        for (NewChannel requested : device.channels()) {
            String component = requested == null || requested.component() == null ? "" : requested.component().trim();
            DiscoveredChannel found = meter.channels().stream()
                    .filter(ch -> ch.component().equals(component))
                    .findFirst()
                    .orElseThrow(() -> new EnergyNotValidException("Urządzenie " + ip + " nie ma kanału pomiarowego „" + component + "”"));
            if (addedComponents.contains(component)) {
                throw new MeterChannelAlreadyExistException("Kanał " + component + " urządzenia " + meter.shellyId() + " jest już dodany");
            }
            if (!seenComponents.add(component)) {
                throw new EnergyNotValidException("Kanał " + component + " urządzenia " + ip + " jest na liście dwa razy");
            }
            String name = requested.name() == null || requested.name().isBlank()
                    ? defaultName(found, meter)
                    : requireName(requested.name());
            channels.add(MeterChannel.builder()
                    .component(component)
                    .name(name)
                    .idRoom(requireRoom(requested.idRoom()))
                    .idDevice(requireDevice(requested.idDevice()))
                    .active(requested.active() == null || requested.active())
                    .workingThresholdW(threshold(requested.workingThresholdW()))
                    // Licznik w chwili dodania = punkt odniesienia; kolektor liczy zużycie od tego momentu.
                    .lastEnergyTotalWh(found.energyTotalWh())
                    .lastReadingEpoch(found.energyTotalWh() == null ? null : Instant.now().getEpochSecond())
                    .build());
        }
        return new Prepared(meter, existing, channels);
    }

    private static void requireSupported(DiscoveredMeter meter) {
        String label = meter.model() + " (" + meter.ip() + ")";
        switch (meter.support()) {
            case SUPPORTED -> {
            }
            case AUTH_REQUIRED -> throw new EnergyNotValidException("Urządzenie " + label
                    + " ma włączone hasło - wyłącz uwierzytelnianie w ustawieniach urządzenia, żeby odczytywać pomiary");
            case UNSUPPORTED_GEN1 -> throw new EnergyNotValidException("Urządzenie " + label + " to Shelly 1. generacji - nie jest obsługiwane");
            case NEEDS_CALIBRATION -> throw new EnergyNotValidException("Urządzenie " + label
                    + " ma pomiar mocy, ale wymaga kalibracji - skalibruj je w aplikacji Shelly i spróbuj ponownie");
            case NO_METERING -> throw new EnergyNotValidException("Urządzenie " + label + " nie mierzy energii");
        }
    }

    /** Nazwa kanału z urządzenia, potem nazwa urządzenia (z numerem kanału, gdy jest ich kilka), na końcu model. */
    static String defaultName(DiscoveredChannel channel, DiscoveredMeter meter) {
        String name;
        if (channel.name() != null && !channel.name().isBlank()) {
            name = channel.name().trim();
        } else if (meter.name() != null && !meter.name().isBlank()) {
            name = meter.channels().size() > 1 ? meter.name().trim() + " (" + channel.component() + ")" : meter.name().trim();
        } else {
            name = meter.channels().size() > 1 ? meter.model() + " (" + channel.component() + ")" : meter.model();
        }
        name = name.replaceAll("\\s+", " ");
        return name.length() > MAX_NAME_LENGTH ? name.substring(0, MAX_NAME_LENGTH) : name;
    }

    private static String requireName(String name) {
        String value = name == null ? "" : name.trim().replaceAll("\\s+", " ");
        if (value.isEmpty()) {
            throw new EnergyNotValidException("Podaj nazwę urządzenia pomiarowego");
        }
        if (value.length() > MAX_NAME_LENGTH) {
            throw new EnergyNotValidException("Nazwa może mieć najwyżej " + MAX_NAME_LENGTH + " znaków");
        }
        return value;
    }

    private Integer requireRoom(Integer idRoom) {
        if (idRoom != null && roomRepository.findById(idRoom).isEmpty()) {
            throw new EnergyNotValidException("Nie ma pokoju o id " + idRoom);
        }
        return idRoom;
    }

    private Integer requireDevice(Integer idDevice) {
        if (idDevice != null && findDeviceUseCase.getDeviceById(idDevice) == null) {
            throw new EnergyNotValidException("Nie ma urządzenia o id " + idDevice + " w module Urządzenia");
        }
        return idDevice;
    }

    private static int threshold(Integer value) {
        if (value == null) {
            return DEFAULT_WORKING_THRESHOLD_W;
        }
        if (value < 1 || value > MAX_WORKING_THRESHOLD_W) {
            throw new EnergyNotValidException("Próg „pracuje” musi być od 1 do " + MAX_WORKING_THRESHOLD_W + " W");
        }
        return value;
    }

    private record Prepared(DiscoveredMeter meter, Optional<PowerMeter> existing, List<MeterChannel> channels) {
    }
}
