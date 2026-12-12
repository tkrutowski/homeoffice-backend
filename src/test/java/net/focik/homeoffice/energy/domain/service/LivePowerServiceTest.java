package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.exception.EnergyLiveUnavailableException;
import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.domain.model.LiveView.EventType;
import net.focik.homeoffice.energy.domain.model.LiveView.State;
import net.focik.homeoffice.energy.domain.port.primary.FindTariffUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.EnergyCycleRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterNetworkPort;
import net.focik.homeoffice.energy.domain.port.secondary.MeterReadingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("LivePowerService - widok na żywo")
class LivePowerServiceTest {

    private static final long T0 = 1_797_015_600_000L; // 11.12.2026 21:00 UTC
    private static final long M = 60_000;
    @Mock private MeterChannelRepository meterChannelRepository;
    @Mock private MeterReadingRepository meterReadingRepository;
    @Mock private MeterNetworkPort meterNetworkPort;
    @Mock private EnergyCycleRepository energyCycleRepository;
    @Mock private FindTariffUseCase findTariffUseCase;
    private LivePowerService service;
    private final PowerMeter washerMeter = PowerMeter.builder().id(1).ip("192.168.1.58").mac("AA").build();
    private final PowerMeter pcMeter = PowerMeter.builder().id(2).ip("192.168.1.176").mac("BB").build();

    @BeforeEach
    void setUp() {
        service = new LivePowerService(meterChannelRepository, meterReadingRepository, meterNetworkPort, energyCycleRepository,
                findTariffUseCase, "G11", true, 2000, 10000, 1.0, 2000, 5, Clock.fixed(Instant.ofEpochMilli(T0), ZoneOffset.UTC));
        when(meterChannelRepository.findAll()).thenReturn(List.of(
                MeterChannel.builder().id(10).name("Pralka").idRoom(4).powerMeter(washerMeter).component("switch:0")
                        .active(true).trackCycles(true).workingThresholdW(15).build(),
                MeterChannel.builder().id(20).name("Komputer").idRoom(1).powerMeter(pcMeter).component("switch:0")
                        .active(true).workingThresholdW(15).lastEnergyTotalWh(5000.0).lastReadingEpoch(T0 / 1000 - 120).build()));
        when(meterReadingRepository.findHourly(anyLong(), anyLong())).thenReturn(List.of(new HourlyEnergy(20, T0 / 1000 - 3600, 300, false)));
    }

    private void devices(double washerW, double washerWh, double pcW, double pcWh) {
        when(meterNetworkPort.readStatuses(anyCollection())).thenReturn(Map.of(
                "192.168.1.58", new MeterStatus("aa", 1L, Map.of("switch:0", new MeterStatus.ChannelReading(washerW, washerWh, 231.0, 0.5))),
                "192.168.1.176", new MeterStatus("BB", 1L, Map.of("switch:0", new MeterStatus.ChannelReading(pcW, pcWh, 230.0, 1.3)))));
    }

    @Test
    @DisplayName("pierwsze zapytanie: stan kanałów, suma domu i pokoi, 'dziś' = godziny z bazy + przyrost licznika")
    void firstCall() {
        devices(0, 100, 306, 5025);
        service.poll(T0);

        LiveView view = service.getLive(null);

        assertThat(view.source()).isEqualTo("LOCAL");
        assertThat(view.house().powerW()).isEqualTo(306.0);
        assertThat(view.house().todayWh()).isEqualTo(325.0);
        assertThat(view.house().todayCostPln()).isEqualTo(0.33);
        assertThat(view.channels()).extracting(LiveView.ChannelLive::name).containsExactly("Komputer", "Pralka");
        assertThat(view.channels().getFirst().state()).isEqualTo(State.WORKING);
        assertThat(view.channels().get(1).state()).isEqualTo(State.OFF);
        assertThat(view.rooms()).contains(new LiveView.RoomPower(1, 306.0));
        assertThat(view.samples()).singleElement().satisfies(s -> assertThat(s.powerW()).containsEntry(20, 306.0));
        assertThat(view.intervalMs()).isEqualTo(2000);
    }

    @Test
    @DisplayName("kolejne zapytanie z kursorem: tylko nowe próbki; kursor z przyszłości (restart) = gap")
    void cursor() {
        devices(0, 100, 300, 5000);
        service.poll(T0);
        long cursor = service.getLive(null).cursor();
        service.poll(T0 + 2000);

        LiveView next = service.getLive(cursor);
        assertThat(next.gap()).isFalse();
        assertThat(next.samples()).singleElement().extracting(LiveView.Sample::at).isEqualTo(T0 + 2000);

        assertThat(service.getLive(cursor + 1000).gap()).isTrue();
    }

    @Test
    @DisplayName("cykl pralki: zdarzenie startu, trwający cykl z energią, zapis i zdarzenie końca")
    void washerCycle() {
        devices(2000, 100, 0, 5000);
        service.poll(T0);
        devices(1900, 150, 0, 5000);
        service.poll(T0 + 2 * M);
        assertThat(service.getLive(null).channels()).filteredOn(c -> c.id() == 10).singleElement()
                .satisfies(c -> assertThat(c.cycle().energyWh()).isEqualTo(50.0));
        devices(1, 1500, 0, 5000);
        service.poll(T0 + 90 * M);
        service.poll(T0 + 96 * M);

        ArgumentCaptor<EnergyCycle> cycle = ArgumentCaptor.forClass(EnergyCycle.class);
        verify(energyCycleRepository).save(cycle.capture());
        assertThat(cycle.getValue().energyWh()).isEqualTo(1400.0);
        assertThat(cycle.getValue().endedAtEpoch() - cycle.getValue().startedAtEpoch()).isEqualTo(90 * 60);
        assertThat(service.getLive(null).events()).extracting(LiveView.LiveEvent::type)
                .containsExactly(EventType.HIGH_POWER, EventType.CYCLE_START, EventType.CYCLE_END);
    }

    @Test
    @DisplayName("brak odpowiedzi 3 razy pod rząd = offline i zdarzenie; po powrocie zdarzenie online")
    void offline() {
        devices(0, 100, 300, 5000);
        service.poll(T0);
        when(meterNetworkPort.readStatuses(anyCollection())).thenReturn(Map.of());
        service.poll(T0 + 2000);
        service.poll(T0 + 4000);
        assertThat(service.getLive(null).channels()).allMatch(c -> c.state() != State.OFFLINE);
        service.poll(T0 + 6000);
        LiveView view = service.getLive(null);
        assertThat(view.channels()).allMatch(c -> c.state() == State.OFFLINE);
        assertThat(view.house().powerW()).isZero();
        devices(0, 100, 300, 5000);
        service.poll(T0 + 8000);
        assertThat(service.getLive(null).events()).extracting(LiveView.LiveEvent::type)
                .containsExactly(EventType.OFFLINE, EventType.OFFLINE, EventType.ONLINE, EventType.ONLINE);
    }

    @Test
    @DisplayName("wyłączony na instancji (EC2) - 503")
    void disabled() {
        LivePowerService off = new LivePowerService(meterChannelRepository, meterReadingRepository, meterNetworkPort,
                energyCycleRepository, findTariffUseCase, "G11", false, 2000, 10000, 1.0, 2000, 5, Clock.systemUTC());
        assertThatThrownBy(() -> off.getLive(null)).isInstanceOf(EnergyLiveUnavailableException.class);
    }

    @Test
    @DisplayName("energia i koszt w opisie zdarzenia: Wh poniżej 1 kWh, \"< 0,01 zł\" zamiast 0,00 zł")
    void formatting() {
        String dec = String.valueOf(java.text.DecimalFormatSymbols.getInstance().getDecimalSeparator());
        assertThat(LivePowerService.formatEnergy(0.5)).isEqualTo("0" + dec + "5 Wh");
        assertThat(LivePowerService.formatEnergy(72.4)).isEqualTo("72 Wh");
        assertThat(LivePowerService.formatEnergy(999.7)).isEqualTo("1" + dec + "00 kWh");
        assertThat(LivePowerService.formatEnergy(1400)).isEqualTo("1" + dec + "40 kWh");
        assertThat(LivePowerService.formatCost(0.0)).isEqualTo("< 0" + dec + "01 zł");
        assertThat(LivePowerService.formatCost(0.07)).isEqualTo("0" + dec + "07 zł");
    }
}
