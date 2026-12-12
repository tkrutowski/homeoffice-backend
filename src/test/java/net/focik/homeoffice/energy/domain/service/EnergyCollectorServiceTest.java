package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.config.JobHeartbeat;
import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterNetworkPort;
import net.focik.homeoffice.energy.domain.port.secondary.MeterReadingRepository;
import net.focik.homeoffice.energy.domain.port.secondary.PowerMeterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("EnergyCollectorService - liczenie zużycia z liczników Shelly")
class EnergyCollectorServiceTest {

    private static final long NOW = 1_797_015_600L; // pełna godzina
    @Mock private MeterChannelRepository meterChannelRepository;
    @Mock private PowerMeterRepository powerMeterRepository;
    @Mock private MeterReadingRepository meterReadingRepository;
    @Mock private MeterNetworkPort meterNetworkPort;
    @Mock private JobHeartbeat jobHeartbeat;
    private EnergyCollectorService service;

    @BeforeEach
    void setUp() {
        service = new EnergyCollectorService(meterChannelRepository, powerMeterRepository, meterReadingRepository,
                meterNetworkPort, jobHeartbeat, true, "192.168.1.0/30", 30,
                Clock.fixed(Instant.ofEpochSecond(NOW), ZoneOffset.UTC));
    }

    private static PowerMeter plug() {
        return PowerMeter.builder().id(7).shellyId("shellyplugmg3-1").mac("AABBCC").ip("192.168.1.176").model("S3PL").build();
    }

    private static MeterChannel channel(PowerMeter pm, Double lastTotal, Long lastAt) {
        return MeterChannel.builder().id(11).powerMeter(pm).component("switch:0").name("Komputer").active(true)
                .lastEnergyTotalWh(lastTotal).lastReadingEpoch(lastAt).build();
    }

    private static MeterStatus status(String mac, double total) {
        return new MeterStatus(mac, 1000L, Map.of("switch:0", new MeterStatus.ChannelReading(300.0, total)));
    }

    @SuppressWarnings("unchecked")
    private List<HourlyEnergy> recorded(double expectedTotal) {
        ArgumentCaptor<List<HourlyEnergy>> energy = ArgumentCaptor.forClass(List.class);
        verify(meterReadingRepository).record(eq(11), eq(expectedTotal), eq(NOW), energy.capture());
        return energy.getValue();
    }

    @Test
    @DisplayName("zwykły odczyt po 5 min: różnica licznika do bieżącej godziny, bez szacunku")
    void regularReading() {
        PowerMeter pm = plug();
        when(meterChannelRepository.findAll()).thenReturn(List.of(channel(pm, 1000.0, NOW - 300)));
        when(meterNetworkPort.readStatus("192.168.1.176")).thenReturn(Optional.of(status("aabbcc", 1025.0)));

        service.collect();

        List<HourlyEnergy> energy = recorded(1025.0);
        assertThat(energy).singleElement().satisfies(h -> {
            assertThat(h.energyWh()).isEqualTo(25.0);
            assertThat(h.estimated()).isFalse();
            assertThat(h.hourStartEpoch()).isEqualTo(NOW - 3600);
        });
        verify(powerMeterRepository).save(argThat(m -> m.getLastSeenAt() != null));
    }

    @Test
    @DisplayName("noc bez Synology (7 h): cała energia z licznika rozłożona na 7 godzin jako szacunek")
    void nightGap() {
        PowerMeter pm = plug();
        when(meterChannelRepository.findAll()).thenReturn(List.of(channel(pm, 1000.0, NOW - 7 * 3600)));
        when(meterNetworkPort.readStatus(any())).thenReturn(Optional.of(status("AABBCC", 1700.0)));

        service.collect();

        List<HourlyEnergy> energy = recorded(1700.0);
        assertThat(energy).hasSize(7).allMatch(HourlyEnergy::estimated);
        assertThat(energy.stream().mapToDouble(HourlyEnergy::energyWh).sum()).isCloseTo(700, within(0.001));
    }

    @Test
    @DisplayName("spadek licznika = zerowanie: liczymy od zera, jako szacunek")
    void counterReset() {
        PowerMeter pm = plug();
        when(meterChannelRepository.findAll()).thenReturn(List.of(channel(pm, 50_000.0, NOW - 300)));
        when(meterNetworkPort.readStatus(any())).thenReturn(Optional.of(status("AABBCC", 12.0)));

        service.collect();

        List<HourlyEnergy> energy = recorded(12.0);
        assertThat(energy).singleElement().satisfies(h -> {
            assertThat(h.energyWh()).isEqualTo(12.0);
            assertThat(h.estimated()).isTrue();
        });
    }

    @Test
    @DisplayName("różnica niemożliwa fizycznie (podmienione urządzenie): nowy punkt odniesienia, zero energii")
    void impossibleJump() {
        PowerMeter pm = plug();
        when(meterChannelRepository.findAll()).thenReturn(List.of(channel(pm, 1000.0, NOW - 300)));
        when(meterNetworkPort.readStatus(any())).thenReturn(Optional.of(status("AABBCC", 900_000.0)));

        service.collect();

        assertThat(recorded(900_000.0)).isEmpty();
    }

    @Test
    @DisplayName("pierwszy odczyt bez punktu odniesienia: tylko zapis licznika")
    void firstReading() {
        PowerMeter pm = plug();
        when(meterChannelRepository.findAll()).thenReturn(List.of(channel(pm, null, null)));
        when(meterNetworkPort.readStatus(any())).thenReturn(Optional.of(status("AABBCC", 5000.0)));

        service.collect();

        assertThat(recorded(5000.0)).isEmpty();
    }

    @Test
    @DisplayName("pod starym adresem inne urządzenie: skan, znalezione po ID pod nowym adresem i odczytane")
    void relocatesById() {
        PowerMeter pm = plug();
        when(meterChannelRepository.findAll()).thenReturn(List.of(channel(pm, 1000.0, NOW - 300)));
        when(meterNetworkPort.readStatus("192.168.1.176")).thenReturn(Optional.of(status("FFFFFF", 1.0)));
        when(meterNetworkPort.probeAll(anyList())).thenReturn(List.of(new DiscoveredMeter("shellyplugmg3-1", "192.168.1.2",
                "AABBCC", "S3PL", "PlugMG3", 3, "1.0", null, MeterSupport.SUPPORTED, List.of(), null)));
        when(meterNetworkPort.readStatus("192.168.1.2")).thenReturn(Optional.of(status("AABBCC", 1010.0)));

        service.collect();

        assertThat(recorded(1010.0)).singleElement().extracting(HourlyEnergy::energyWh).isEqualTo(10.0);
        verify(powerMeterRepository).save(argThat(m -> "192.168.1.2".equals(m.getIp())));
    }

    @Test
    @DisplayName("urządzenie nie odpowiada: skan najwyżej raz na 30 min, energia doliczy się po powrocie")
    void unreachableRescanLimited() {
        PowerMeter pm = plug();
        when(meterChannelRepository.findAll()).thenReturn(List.of(channel(pm, 1000.0, NOW - 300)));
        when(meterNetworkPort.readStatus(any())).thenReturn(Optional.empty());
        when(meterNetworkPort.probeAll(anyList())).thenReturn(List.of());

        service.collect();
        service.collect();

        verify(meterNetworkPort, times(1)).probeAll(anyList());
        verifyNoInteractions(meterReadingRepository);
    }

    @Test
    @DisplayName("wyłączony kolektor nic nie robi; nieaktywne kanały są pomijane")
    void disabledAndInactive() {
        EnergyCollectorService disabled = new EnergyCollectorService(meterChannelRepository, powerMeterRepository,
                meterReadingRepository, meterNetworkPort, jobHeartbeat, false, "192.168.1.0/30", 30, Clock.systemUTC());
        disabled.scheduledCollect();
        verifyNoInteractions(meterChannelRepository, jobHeartbeat);

        PowerMeter pm = plug();
        when(meterChannelRepository.findAll()).thenReturn(List.of(channel(pm, 1.0, NOW - 300).toBuilder().active(false).build()));
        service.scheduledCollect();
        verifyNoInteractions(meterNetworkPort);
        verify(jobHeartbeat).ran("energy_collector");
    }
}
