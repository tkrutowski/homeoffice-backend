package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterNetworkPort;
import net.focik.homeoffice.energy.domain.port.secondary.PowerMeterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("MeterDiscoveryService - skan sieci i oznaczanie dodanych urządzeń")
class MeterDiscoveryServiceTest {

    @Mock private MeterNetworkPort meterNetworkPort;
    @Mock private PowerMeterRepository powerMeterRepository;
    @Mock private MeterChannelRepository meterChannelRepository;
    private MeterDiscoveryService service;

    @BeforeEach
    void setUp() {
        service = new MeterDiscoveryService(meterNetworkPort, powerMeterRepository, meterChannelRepository, "192.168.1.0/24");
    }

    private static DiscoveredMeter twoPm(String ip) {
        return new DiscoveredMeter("shelly2pmg3-80b54e2e775c", ip, null, "S3SW-002P16EU", "S2PMG3", 3, "1.4.0", null,
                MeterSupport.SUPPORTED, List.of(new DiscoveredChannel("switch:0", null, 6.0, 1.0, null),
                new DiscoveredChannel("switch:1", null, 0.0, 1.0, null)), null);
    }

    private static DiscoveredMeter plug(String ip) {
        return new DiscoveredMeter("shellyplugmg3-90706955a404", ip, null, "S3PL-30110EU", "PlugMG3", 3, "1.8.99", null,
                MeterSupport.SUPPORTED, List.of(new DiscoveredChannel("switch:0", null, 333.9, 1.0, null)), null);
    }

    @Test
    @DisplayName("domyślny zakres, wynik posortowany numerycznie po IP, dodane kanały oznaczone, nowe IP zapisane")
    void scanMarksAddedAndRefreshesIp() {
        PowerMeter known = PowerMeter.builder().id(7).shellyId("shelly2pmg3-80b54e2e775c").ip("192.168.1.50").build();
        when(meterNetworkPort.probeAll(anyList())).thenReturn(List.of(twoPm("192.168.1.204"), plug("192.168.1.9")));
        when(powerMeterRepository.findAll()).thenReturn(List.of(known));
        when(meterChannelRepository.findAll()).thenReturn(List.of(
                MeterChannel.builder().id(31).component("switch:1").powerMeter(known).build()));

        List<DiscoveredMeter> result = service.scan(null);

        assertThat(result).extracting(DiscoveredMeter::ip).containsExactly("192.168.1.9", "192.168.1.204");
        DiscoveredMeter added = result.get(1);
        assertThat(added.idPowerMeter()).isEqualTo(7);
        assertThat(added.channels()).extracting(DiscoveredChannel::idMeterChannel).containsExactly(null, 31);
        assertThat(result.getFirst().idPowerMeter()).isNull();

        ArgumentCaptor<PowerMeter> saved = ArgumentCaptor.forClass(PowerMeter.class);
        verify(powerMeterRepository).save(saved.capture());
        assertThat(saved.getValue().getIp()).isEqualTo("192.168.1.204");
        assertThat(saved.getValue().getLastSeenAt()).isNotNull();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> hosts = ArgumentCaptor.forClass(List.class);
        verify(meterNetworkPort).probeAll(hosts.capture());
        assertThat(hosts.getValue()).hasSize(254);
    }

    @Test
    @DisplayName("sprawdzenie adresu bez urządzenia Shelly to 400 z adresem w treści")
    void probeNothing() {
        when(meterNetworkPort.probe("192.168.1.77")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.probe("192.168.1.77"))
                .isInstanceOf(EnergyNotValidException.class).hasMessageContaining("192.168.1.77");
    }

    @Test
    @DisplayName("adres publiczny odrzucony bez odpytywania")
    void probePublic() {
        assertThatThrownBy(() -> service.probe("8.8.8.8")).isInstanceOf(EnergyNotValidException.class);
        verifyNoInteractions(meterNetworkPort);
    }
}
