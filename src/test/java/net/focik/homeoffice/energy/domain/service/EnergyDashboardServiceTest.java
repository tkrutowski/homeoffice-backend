package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.domain.model.EnergyDashboard.Period;
import net.focik.homeoffice.energy.domain.port.primary.FindBillUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindConsumptionUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindMeterReadingUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindTariffUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Optional;

import static net.focik.homeoffice.energy.domain.service.EneaBillFixture.pln;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("EnergyDashboardService - Pulpit")
class EnergyDashboardServiceTest {

    private static final ZoneId PL = ZoneId.of("Europe/Warsaw");
    @Mock private FindBillUseCase findBillUseCase;
    @Mock private FindTariffUseCase findTariffUseCase;
    @Mock private FindConsumptionUseCase findConsumptionUseCase;
    @Mock private FindMeterReadingUseCase findMeterReadingUseCase;
    @Mock private MeterChannelRepository meterChannelRepository;

    private static long epoch(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(PL).toEpochSecond();
    }

    @Test
    @DisplayName("okres po ostatnim rachunku (61 dni); bez rachunku - bieżący miesiąc; zaległy okres przesuwany")
    void period() {
        Bill bill = EneaBillFixture.bill().toBuilder().id(7).build();
        assertThat(EnergyDashboardService.period(bill, LocalDate.of(2026, 12, 10)))
                .isEqualTo(new Period(LocalDate.of(2026, 11, 12), LocalDate.of(2027, 1, 11), 29, 61, 7));
        assertThat(EnergyDashboardService.period(bill, LocalDate.of(2027, 1, 20)).from()).isEqualTo(LocalDate.of(2027, 1, 12));
        assertThat(EnergyDashboardService.period(null, LocalDate.of(2026, 12, 10)))
                .isEqualTo(new Period(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), 10, 31, null));
    }

    @Test
    @DisplayName("szacunek z licznika + pomiary po odczycie / pokrycie, prognoza i koszt wg cennika, opłata mocowa")
    void dashboard() {
        Clock clock = Clock.fixed(LocalDateTime.parse("2026-12-10T18:00").atZone(PL).toInstant(), PL);
        EnergyDashboardService service = new EnergyDashboardService(findBillUseCase, findTariffUseCase, findConsumptionUseCase,
                findMeterReadingUseCase, meterChannelRepository, "G11", 0.9743, List.of(500, 1200, 2800), List.of(4.29, 10.31, 17.18, 24.05), clock);
        Bill bill = EneaBillFixture.bill().toBuilder().id(7).build();
        when(findBillUseCase.findAllBills()).thenReturn(List.of(bill));
        Tariff tariff = Tariff.builder().name("G11").validFrom(LocalDate.of(2026, 10, 1)).build();
        when(findTariffUseCase.findValidAt("G11", LocalDate.of(2026, 12, 10))).thenReturn(Optional.of(
                new TariffSummary(tariff, null, pln("0.7921"), pln("0.9743"), pln("34.46"), pln("42.39"))));
        when(findMeterReadingUseCase.findReadings(any(), any())).thenReturn(List.of(
                new MeterReadingRow(null, LocalDate.of(2026, 11, 11), null, new BigDecimal("12977"), MeterReadingRow.Source.BILL, 7, null),
                new MeterReadingRow(1, LocalDate.of(2026, 12, 10), LocalTime.of(12, 0), new BigDecimal("13331"), MeterReadingRow.Source.MANUAL, null, null)));
        long start = epoch("2026-11-12T00:00");
        when(findConsumptionUseCase.measuredBetween(eq(start), eq(epoch("2026-12-10T12:00")))).thenReturn(new MeasuredEnergy(300, true));
        when(findConsumptionUseCase.measuredBetween(eq(start), eq(epoch("2026-12-10T18:00")))).thenReturn(new MeasuredEnergy(303, true));
        when(findConsumptionUseCase.findRoomDaily(any(), any())).thenReturn(List.of(
                new RoomDailyConsumption(1, LocalDate.of(2026, 11, 20), 200_000, RoomDailyConsumption.Source.COLLECTOR, false),
                new RoomDailyConsumption(2, LocalDate.of(2026, 11, 20), 103_000, RoomDailyConsumption.Source.COLLECTOR, false)));
        when(findConsumptionUseCase.findConsumption(any(), any(), eq(Granularity.DAY))).thenReturn(List.of());
        when(findConsumptionUseCase.findConsumption(any(), any(), eq(Granularity.HOUR))).thenReturn(List.of(
                new ConsumptionPoint(1, LocalDateTime.parse("2026-12-09T02:00"), 120, true),
                new ConsumptionPoint(2, LocalDateTime.parse("2026-12-09T03:00"), 360, true)));

        EnergyDashboard d = service.getDashboard();

        assertThat(d.period().day()).isEqualTo(29);
        assertThat(d.consumption().meterKwh()).isEqualTo(354.0);
        assertThat(d.consumption().coveragePercent()).isEqualTo(84.7);
        assertThat(d.consumption().estimatedKwh()).isCloseTo(357.5, within(0.1));
        assertThat(d.unmeasuredKwh()).isCloseTo(54.5, within(0.1));
        assertThat(d.forecast().kwh()).isCloseTo(758.5, within(0.5));
        assertThat(d.forecast().costPln()).isCloseTo(823.9, within(1.0));
        assertThat(d.rooms()).extracting(EnergyDashboard.RoomShare::idRoom).containsExactly(1, 2);
        assertThat(d.baseLoad().watts()).isEqualTo(120.0);
        assertThat(d.capacityFee().basisYear()).isEqualTo(2025);
        assertThat(d.capacityFee().basisKwh()).isEqualTo(3996.0);
        assertThat(d.capacityFee().currentTier()).isEqualTo(new EnergyDashboard.CapacityTier(2800, null, 29.58));
        assertThat(d.capacityFee().lowerThresholdKwh()).isEqualTo(2800);
        assertThat(d.capacityFee().yearlySavingsPln()).isEqualTo(101.40);
        assertThat(d.price().marginalGrossPerKwh()).isEqualTo(0.9743);
        assertThat(d.lastYearKwh()).isNull();
    }

    @Test
    @DisplayName("rok wcześniej: rachunek za ten sam okres przeskalowany do długości okresu")
    void lastYear() {
        Bill lastYear = EneaBillFixture.bill().toBuilder().periodFrom(LocalDate.of(2025, 11, 12)).periodTo(LocalDate.of(2026, 1, 11))
                .consumptionKwh(new BigDecimal("702")).build();
        Period period = new Period(LocalDate.of(2026, 11, 12), LocalDate.of(2027, 1, 11), 29, 61, 7);
        assertThat(EnergyDashboardService.lastYearKwh(List.of(lastYear), period)).isEqualTo(702.0);
    }
}
