package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.devices.domain.model.Device;
import net.focik.homeoffice.devices.domain.port.primary.FindDeviceUseCase;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.exception.MeterChannelAlreadyExistException;
import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.domain.model.NewMeterDevice.NewChannel;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterNetworkPort;
import net.focik.homeoffice.energy.domain.port.secondary.PowerMeterRepository;
import net.focik.homeoffice.energy.domain.port.secondary.RoomRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("MeterChannelService - dodawanie i edycja urządzeń pomiarowych")
class MeterChannelServiceTest {

    @Mock private MeterChannelRepository meterChannelRepository;
    @Mock private PowerMeterRepository powerMeterRepository;
    @Mock private RoomRepository roomRepository;
    @Mock private MeterNetworkPort meterNetworkPort;
    @Mock private FindDeviceUseCase findDeviceUseCase;
    @InjectMocks private MeterChannelService service;

    private static DiscoveredMeter plug(String ip) {
        return new DiscoveredMeter("shellyplugmg3-90706955a404", ip, "90706955A404", "S3PL-30110EU", "PlugMG3", 3,
                "1.8.99", null, MeterSupport.SUPPORTED,
                List.of(new DiscoveredChannel("switch:0", null, 333.9, 374665.2, null)), null);
    }

    private static DiscoveredMeter twoPm(String ip) {
        return new DiscoveredMeter("shelly2pmg3-80b54e2e775c", ip, "80B54E2E775C", "S3SW-002P16EU", "S2PMG3", 3,
                "1.4.0", "Rolety", MeterSupport.SUPPORTED,
                List.of(new DiscoveredChannel("switch:0", null, 6.0, 10.0, null),
                        new DiscoveredChannel("switch:1", null, 0.0, 5.0, null)), null);
    }

    private void saveReturnsWithIds() {
        when(powerMeterRepository.save(any())).thenAnswer(inv -> {
            PowerMeter pm = inv.getArgument(0);
            if (pm.getId() == null) {
                pm.setId(100);
            }
            return pm;
        });
        when(meterChannelRepository.save(any())).thenAnswer(inv -> {
            MeterChannel ch = inv.getArgument(0);
            return ch.toBuilder().id(200).build();
        });
    }

    @Test
    @DisplayName("nowe urządzenie: zapisuje Shelly z danymi z urządzenia i kanał z pokojem")
    void addsNewMeter() {
        when(meterNetworkPort.probe("192.168.1.176")).thenReturn(Optional.of(plug("192.168.1.176")));
        when(powerMeterRepository.findByShellyId("shellyplugmg3-90706955a404")).thenReturn(Optional.empty());
        when(roomRepository.findById(1)).thenReturn(Optional.of(Room.builder().id(1).name("Salon").build()));
        saveReturnsWithIds();

        List<MeterChannel> added = service.addChannels(List.of(new NewMeterDevice("192.168.1.176",
                List.of(new NewChannel("switch:0", " Komputer ", 1, null, null, null)))));

        assertThat(added).hasSize(1);
        MeterChannel ch = added.getFirst();
        assertThat(ch.getName()).isEqualTo("Komputer");
        assertThat(ch.getIdRoom()).isEqualTo(1);
        assertThat(ch.isActive()).isTrue();
        assertThat(ch.getWorkingThresholdW()).isEqualTo(MeterChannelService.DEFAULT_WORKING_THRESHOLD_W);
        assertThat(ch.getPowerMeter().getModel()).isEqualTo("S3PL-30110EU");
        assertThat(ch.getPowerMeter().getIp()).isEqualTo("192.168.1.176");
        assertThat(ch.getPowerMeter().getLastSeenAt()).isNotNull();
    }

    @Test
    @DisplayName("bez nazwy: nazwa z urządzenia z numerem kanału, gdy kanałów jest kilka; inaczej model")
    void defaultNames() {
        DiscoveredMeter twoPm = twoPm("192.168.1.204");
        assertThat(MeterChannelService.defaultName(twoPm.channels().get(1), twoPm)).isEqualTo("Rolety (switch:1)");
        DiscoveredMeter plug = plug("192.168.1.176");
        assertThat(MeterChannelService.defaultName(plug.channels().getFirst(), plug)).isEqualTo("S3PL-30110EU");
    }

    @Test
    @DisplayName("drugi kanał istniejącego urządzenia: Shelly aktualizowane (nowe IP), nie dublowane")
    void addsChannelToExistingMeter() {
        PowerMeter existing = PowerMeter.builder().id(7).shellyId("shelly2pmg3-80b54e2e775c").ip("192.168.1.50").build();
        when(meterNetworkPort.probe("192.168.1.204")).thenReturn(Optional.of(twoPm("192.168.1.204")));
        when(powerMeterRepository.findByShellyId("shelly2pmg3-80b54e2e775c")).thenReturn(Optional.of(existing));
        when(meterChannelRepository.findByPowerMeterId(7)).thenReturn(List.of(
                MeterChannel.builder().id(1).component("switch:0").powerMeter(existing).build()));
        saveReturnsWithIds();

        List<MeterChannel> added = service.addChannels(List.of(new NewMeterDevice("192.168.1.204",
                List.of(new NewChannel("switch:1", "Rolety sypialnia", null, null, true, 5)))));

        assertThat(added).singleElement().satisfies(ch -> {
            assertThat(ch.getPowerMeter().getId()).isEqualTo(7);
            assertThat(ch.getPowerMeter().getIp()).isEqualTo("192.168.1.204");
            assertThat(ch.getWorkingThresholdW()).isEqualTo(5);
        });
    }

    @Test
    @DisplayName("kanał już dodany to 409, nic nie jest zapisywane")
    void rejectsExistingChannel() {
        PowerMeter existing = PowerMeter.builder().id(7).shellyId("shellyplugmg3-90706955a404").build();
        when(meterNetworkPort.probe("192.168.1.176")).thenReturn(Optional.of(plug("192.168.1.176")));
        when(powerMeterRepository.findByShellyId(any())).thenReturn(Optional.of(existing));
        when(meterChannelRepository.findByPowerMeterId(7)).thenReturn(List.of(
                MeterChannel.builder().id(1).component("switch:0").powerMeter(existing).build()));

        assertThatThrownBy(() -> service.addChannels(List.of(new NewMeterDevice("192.168.1.176",
                List.of(new NewChannel("switch:0", "Komputer", null, null, null, null))))))
                .isInstanceOf(MeterChannelAlreadyExistException.class);
        verify(powerMeterRepository, never()).save(any());
        verify(meterChannelRepository, never()).save(any());
    }

    @Test
    @DisplayName("błąd w drugim urządzeniu: pierwsze też nie zostaje zapisane")
    void validatesAllBeforeSaving() {
        when(meterNetworkPort.probe("192.168.1.176")).thenReturn(Optional.of(plug("192.168.1.176")));
        when(powerMeterRepository.findByShellyId(any())).thenReturn(Optional.empty());
        when(meterNetworkPort.probe("192.168.1.99")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.addChannels(List.of(
                new NewMeterDevice("192.168.1.176", List.of(new NewChannel("switch:0", "Komputer", null, null, null, null))),
                new NewMeterDevice("192.168.1.99", List.of(new NewChannel("switch:0", "Lampa", null, null, null, null))))))
                .isInstanceOf(EnergyNotValidException.class)
                .hasMessageContaining("192.168.1.99");
        verify(powerMeterRepository, never()).save(any());
    }

    @Test
    @DisplayName("urządzenie z hasłem, bez pomiaru albo nieznany kanał - czytelny błąd 400")
    void unsupported() {
        DiscoveredMeter presence = new DiscoveredMeter("shellypresence-e8f60a7b8674", "192.168.1.216", null, "S4SN", "PresenceG4", 4,
                "1.0", null, MeterSupport.NO_METERING, List.of(), null);
        when(meterNetworkPort.probe("192.168.1.216")).thenReturn(Optional.of(presence));
        assertThatThrownBy(() -> service.addChannels(List.of(new NewMeterDevice("192.168.1.216",
                List.of(new NewChannel("switch:0", "X", null, null, null, null))))))
                .isInstanceOf(EnergyNotValidException.class).hasMessageContaining("nie mierzy energii");

        when(meterNetworkPort.probe("192.168.1.176")).thenReturn(Optional.of(plug("192.168.1.176")));
        when(powerMeterRepository.findByShellyId(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.addChannels(List.of(new NewMeterDevice("192.168.1.176",
                List.of(new NewChannel("pm1:0", "X", null, null, null, null))))))
                .isInstanceOf(EnergyNotValidException.class).hasMessageContaining("pm1:0");
    }

    @Test
    @DisplayName("adres spoza sieci domowej odrzucony, zanim backend cokolwiek odpyta")
    void rejectsPublicAddress() {
        assertThatThrownBy(() -> service.addChannels(List.of(new NewMeterDevice("8.8.8.8",
                List.of(new NewChannel("switch:0", "X", null, null, null, null))))))
                .isInstanceOf(EnergyNotValidException.class);
        verifyNoInteractions(meterNetworkPort);
    }

    @Test
    @DisplayName("edycja: nazwa, pokój, urządzenie, aktywność i próg; komponent zostaje")
    void update() {
        PowerMeter pm = PowerMeter.builder().id(7).build();
        MeterChannel existing = MeterChannel.builder().id(1).powerMeter(pm).component("switch:0").name("S3PL")
                .active(true).workingThresholdW(15).build();
        when(meterChannelRepository.findById(1)).thenReturn(Optional.of(existing));
        when(roomRepository.findById(2)).thenReturn(Optional.of(Room.builder().id(2).build()));
        when(findDeviceUseCase.getDeviceById(55)).thenReturn(new Device());
        when(meterChannelRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        MeterChannel updated = service.updateChannel(existing.toBuilder().component("pm1:0").name("Zmywarka")
                .idRoom(2).idDevice(55).active(false).workingThresholdW(null).build());

        assertThat(updated.getComponent()).isEqualTo("switch:0");
        assertThat(updated.getName()).isEqualTo("Zmywarka");
        assertThat(updated.getIdRoom()).isEqualTo(2);
        assertThat(updated.getIdDevice()).isEqualTo(55);
        assertThat(updated.isActive()).isFalse();
        assertThat(updated.getWorkingThresholdW()).isEqualTo(MeterChannelService.DEFAULT_WORKING_THRESHOLD_W);
    }

    @Test
    @DisplayName("powiązanie z nieistniejącym urządzeniem z modułu Urządzenia to 400")
    void updateWithMissingDevice() {
        MeterChannel existing = MeterChannel.builder().id(1).powerMeter(PowerMeter.builder().id(7).build())
                .component("switch:0").name("X").build();
        when(meterChannelRepository.findById(1)).thenReturn(Optional.of(existing));
        when(findDeviceUseCase.getDeviceById(55)).thenReturn(null);

        assertThatThrownBy(() -> service.updateChannel(existing.toBuilder().idDevice(55).build()))
                .isInstanceOf(EnergyNotValidException.class);
    }

    @Test
    @DisplayName("usunięcie ostatniego kanału usuwa też urządzenie Shelly")
    void deleteLastChannelRemovesMeter() {
        MeterChannel existing = MeterChannel.builder().id(1).powerMeter(PowerMeter.builder().id(7).build()).build();
        when(meterChannelRepository.findById(1)).thenReturn(Optional.of(existing));
        when(meterChannelRepository.findByPowerMeterId(7)).thenReturn(List.of());

        service.deleteChannel(1);

        verify(meterChannelRepository).delete(1);
        verify(powerMeterRepository).delete(7);
    }

    @Test
    @DisplayName("usunięcie jednego z dwóch kanałów zostawia urządzenie Shelly")
    void deleteOneOfTwoChannels() {
        PowerMeter pm = PowerMeter.builder().id(7).build();
        when(meterChannelRepository.findById(1)).thenReturn(Optional.of(MeterChannel.builder().id(1).powerMeter(pm).build()));
        when(meterChannelRepository.findByPowerMeterId(7)).thenReturn(List.of(MeterChannel.builder().id(2).powerMeter(pm).build()));

        service.deleteChannel(1);

        verify(powerMeterRepository, never()).delete(any());
    }
}
