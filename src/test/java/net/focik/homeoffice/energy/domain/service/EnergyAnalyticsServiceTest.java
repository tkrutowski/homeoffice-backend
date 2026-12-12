package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.domain.model.EnergyAnalytics.*;
import net.focik.homeoffice.energy.domain.port.primary.FindBillUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindConsumptionUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindMeterReadingUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindTariffUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.EnergyCycleRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterReadingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("EnergyAnalyticsService - analizy")
class EnergyAnalyticsServiceTest {

    private static final ZoneId PL = ZoneId.of("Europe/Warsaw");
    @Mock private MeterReadingRepository meterReadingRepository;
    @Mock private MeterChannelRepository meterChannelRepository;
    @Mock private EnergyCycleRepository energyCycleRepository;
    @Mock private FindTariffUseCase findTariffUseCase;
    @Mock private FindMeterReadingUseCase findMeterReadingUseCase;
    @Mock private FindBillUseCase findBillUseCase;
    @Mock private FindConsumptionUseCase findConsumptionUseCase;
    private EnergyAnalyticsService service;

    @BeforeEach
    void setUp() {
        service = new EnergyAnalyticsService(meterReadingRepository, meterChannelRepository, energyCycleRepository, findTariffUseCase,
                findMeterReadingUseCase, findBillUseCase, findConsumptionUseCase, List.of(13, 14, 22, 23, 0, 1, 2, 3, 4, 5),
                List.of("G11", "G12", "G12w"), "G11", 0.9743,
                Clock.fixed(LocalDateTime.parse("2026-12-12T10:00").atZone(PL).toInstant(), PL));
        when(findTariffUseCase.findValidAt(eq("G11"), any())).thenReturn(Optional.of(TariffService.summary(EneaTariffsFixture.g11(), List.of())));
        when(findTariffUseCase.findValidAt(eq("G12"), any())).thenReturn(Optional.of(TariffService.summary(EneaTariffsFixture.g12(), List.of())));
        when(findTariffUseCase.findValidAt(eq("G12w"), any())).thenReturn(Optional.of(TariffService.summary(EneaTariffsFixture.g12w(), List.of())));
        when(meterChannelRepository.findAll()).thenReturn(List.of(
                MeterChannel.builder().id(1).name("Komputer").idRoom(1).build(),
                MeterChannel.builder().id(2).name("Lodówka").idRoom(2).build()));
        when(findMeterReadingUseCase.findIntervals(any(), any())).thenReturn(List.of());
        when(findBillUseCase.findAllBills()).thenReturn(List.of());
    }

    private static long epoch(LocalDateTime t) {
        return t.atZone(PL).toEpochSecond();
    }

    /** 30 dni od 2026-11-01: 100 Wh każdej godziny + 900 Wh dodatkowo w godzinach 18-20 (wieczór). */
    private List<HourlyEnergy> profile() {
        List<HourlyEnergy> list = new ArrayList<>();
        for (LocalDateTime t = LocalDateTime.parse("2026-11-01T00:00"); t.isBefore(LocalDateTime.parse("2026-12-01T00:00")); t = t.plusHours(1)) {
            double wh = 100 + (t.getHour() >= 18 && t.getHour() < 21 ? 900 : 0);
            list.add(new HourlyEnergy(1, epoch(t), wh, t.getHour() < 6));
        }
        return list;
    }

    @Test
    @DisplayName("symulacja: G11 = kWh × 0,9743 + opłaty stałe; udział tańszej strefy G12 = 10/24 bazy; wieczory drogie")
    void simulation() {
        when(meterReadingRepository.findHourly(anyLong(), anyLong())).thenReturn(profile());

        TariffSimulation sim = service.simulateTariffs(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertThat(sim.measuredKwh()).isEqualTo(153.0); // 30 × (2,4 + 2,7)
        assertThat(sim.scaleFactor()).isEqualTo(1.0);
        TariffResult g11 = sim.results().stream().filter(r -> r.tariff().equals("G11")).findFirst().orElseThrow();
        assertThat(g11.energyCostPln()).isCloseTo(153 * 0.974283, within(0.02));
        assertThat(g11.fixedCostPln()).isCloseTo(42.3858 * 30 / (365.25 / 12), within(0.02));
        assertThat(g11.differencePln()).isZero();
        TariffResult g12 = sim.results().stream().filter(r -> r.tariff().equals("G12")).findFirst().orElseThrow();
        assertThat(g12.cheapSharePercent()).isCloseTo(30 * 10 * 0.1 / 153 * 100, within(0.1));
        assertThat(g12.differencePln()).isPositive(); // większość energii wieczorem w strefie dziennej - G12 droższa
        assertThat(sim.results().getFirst().tariff()).isEqualTo("G11");
    }

    @Test
    @DisplayName("mapa cieplna: średnia moc wg dnia tygodnia i godziny, udział szacunku nocą")
    void heatmap() {
        when(meterReadingRepository.findHourly(anyLong(), anyLong())).thenReturn(profile());

        Heatmap map = service.heatmap(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), null, null);

        assertThat(map.cells()).hasSize(168);
        assertThat(map.maxWatts()).isEqualTo(1000.0);
        HeatmapCell evening = map.cells().stream().filter(c -> c.dayOfWeek() == 1 && c.hour() == 19).findFirst().orElseThrow();
        assertThat(evening.avgWatts()).isEqualTo(1000.0);
        HeatmapCell night = map.cells().stream().filter(c -> c.dayOfWeek() == 1 && c.hour() == 3).findFirst().orElseThrow();
        assertThat(night.estimatedShare()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("zmiany zużycia: lodówka +25% w ostatnich 30 dniach")
    void changes() {
        List<HourlyEnergy> list = new ArrayList<>();
        for (LocalDate d = LocalDate.of(2026, 9, 13); d.isBefore(LocalDate.of(2026, 12, 12)); d = d.plusDays(1)) {
            double wh = d.isBefore(LocalDate.of(2026, 11, 12)) ? 800 : 1000;
            list.add(new HourlyEnergy(2, epoch(d.atTime(12, 0)), wh, false));
        }
        when(meterReadingRepository.findHourly(anyLong(), anyLong())).thenReturn(list);

        assertThat(service.consumptionChanges(30)).singleElement().satisfies(c -> {
            assertThat(c.name()).isEqualTo("Lodówka");
            assertThat(c.changePercent()).isEqualTo(25.0);
        });
    }

    @Test
    @DisplayName("cykle: liczba, średnia energia i koszt, trend względem poprzedniego okresu")
    void cycles() {
        long start = epoch(LocalDateTime.parse("2026-11-10T19:00"));
        when(energyCycleRepository.find(anyLong(), anyLong(), isNull())).thenAnswer(inv -> {
            long from = inv.getArgument(0);
            return from >= epoch(LocalDateTime.parse("2026-11-01T00:00"))
                    ? List.of(new EnergyCycle(1L, 1, start, start + 7200, 2000, 2100), new EnergyCycle(2L, 1, start + 86400, start + 86400 + 3600, 1000, 2000))
                    : List.of(new EnergyCycle(3L, 1, start - 40 * 86400, start - 40 * 86400 + 3600, 1000, 2000));
        });

        List<CycleStats> stats = service.cycleStats(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertThat(stats).singleElement().satisfies(s -> {
            assertThat(s.count()).isEqualTo(2);
            assertThat(s.avgKwh()).isEqualTo(1.5);
            assertThat(s.avgMinutes()).isEqualTo(90.0);
            assertThat(s.avgCostPln()).isEqualTo(1.46);
            assertThat(s.trendPercent()).isEqualTo(50.0);
        });
    }
}
