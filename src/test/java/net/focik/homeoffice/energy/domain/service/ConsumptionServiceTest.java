package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.ConsumptionPoint;
import net.focik.homeoffice.energy.domain.model.Granularity;
import net.focik.homeoffice.energy.domain.model.HourlyEnergy;
import net.focik.homeoffice.energy.domain.model.MeasuredEnergy;
import net.focik.homeoffice.energy.domain.model.MeterChannel;
import net.focik.homeoffice.energy.domain.model.RoomDailyConsumption;
import net.focik.homeoffice.energy.domain.model.RoomDailyEnergy;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.domain.port.secondary.MeterReadingRepository;
import net.focik.homeoffice.energy.domain.port.secondary.RoomDailyImportRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ConsumptionService - historia zużycia w czasie polskim")
class ConsumptionServiceTest {

    private static final ZoneId PL = ZoneId.of("Europe/Warsaw");
    @Mock private MeterReadingRepository meterReadingRepository;
    @Mock private MeterChannelRepository meterChannelRepository;
    @Mock private RoomDailyImportRepository roomDailyImportRepository;
    @InjectMocks private ConsumptionService service;

    private static long epoch(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(PL).toEpochSecond();
    }

    @Test
    @DisplayName("dni liczone od północy czasu polskiego (23:00 UTC zimą to już następny dzień)")
    void daysInPolishTime() {
        LocalDate from = LocalDate.of(2026, 12, 10);
        LocalDate to = LocalDate.of(2026, 12, 11);
        when(meterReadingRepository.findHourly(epoch("2026-12-10T00:00"), epoch("2026-12-12T00:00"))).thenReturn(List.of(
                new HourlyEnergy(1, epoch("2026-12-10T23:00"), 100, false),
                new HourlyEnergy(1, epoch("2026-12-11T00:00"), 90, true),
                new HourlyEnergy(1, epoch("2026-12-11T01:00"), 10, false),
                new HourlyEnergy(2, epoch("2026-12-11T01:00"), 5, false)));

        List<ConsumptionPoint> result = service.findConsumption(from, to, Granularity.DAY);

        assertThat(result).containsExactly(
                new ConsumptionPoint(1, LocalDateTime.parse("2026-12-10T00:00"), 100, false),
                new ConsumptionPoint(1, LocalDateTime.parse("2026-12-11T00:00"), 100, true),
                new ConsumptionPoint(2, LocalDateTime.parse("2026-12-11T00:00"), 5, false));
    }

    @Test
    @DisplayName("filtr kanału: tylko historia tego kanału, z zapytaniem zawężonym w bazie")
    void singleChannel() {
        LocalDate day = LocalDate.of(2026, 12, 11);
        when(meterReadingRepository.findHourly(epoch("2026-12-11T00:00"), epoch("2026-12-12T00:00"), 7)).thenReturn(List.of(
                new HourlyEnergy(7, epoch("2026-12-11T05:00"), 40, true),
                new HourlyEnergy(7, epoch("2026-12-11T18:00"), 60, false)));

        assertThat(service.findConsumption(day, day, Granularity.DAY, 7))
                .containsExactly(new ConsumptionPoint(7, LocalDateTime.parse("2026-12-11T00:00"), 100, true));
    }

    @Test
    @DisplayName("miesiące i godziny")
    void monthsAndHours() {
        assertThat(ConsumptionService.periodStart(epoch("2026-11-30T23:00"), Granularity.MONTH))
                .isEqualTo(LocalDateTime.parse("2026-11-01T00:00"));
        assertThat(ConsumptionService.periodStart(epoch("2026-11-30T23:00"), Granularity.HOUR))
                .isEqualTo(LocalDateTime.parse("2026-11-30T23:00"));
    }

    @Test
    @DisplayName("za długi zakres dla podziału godzinowego i odwrócone daty to 400")
    void validation() {
        assertThatThrownBy(() -> service.findConsumption(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 1), Granularity.HOUR))
                .isInstanceOf(EnergyNotValidException.class);
        assertThatThrownBy(() -> service.findConsumption(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 1, 1), Granularity.DAY))
                .isInstanceOf(EnergyNotValidException.class);
    }

    @Test
    @DisplayName("pokoje dziennie: przed pierwszym pełnym dniem kolektora import z chmury, od niego pomiary")
    void roomDailyCutover() {
        LocalDate from = LocalDate.of(2026, 12, 10);
        LocalDate to = LocalDate.of(2026, 12, 12);
        // kolektor wystartował 11.12 o 14:00 -> pierwszy pełny dzień 12.12
        when(meterReadingRepository.findFirstHourEpoch()).thenReturn(Optional.of(epoch("2026-12-11T14:00")));
        when(meterReadingRepository.findHourly(anyLong(), anyLong())).thenReturn(List.of(
                new HourlyEnergy(1, epoch("2026-12-11T14:00"), 50, false),
                new HourlyEnergy(1, epoch("2026-12-12T10:00"), 70, false),
                new HourlyEnergy(2, epoch("2026-12-12T10:00"), 30, true),
                new HourlyEnergy(3, epoch("2026-12-12T10:00"), 9, false)));
        when(meterChannelRepository.findAll()).thenReturn(List.of(
                MeterChannel.builder().id(1).idRoom(5).build(),
                MeterChannel.builder().id(2).idRoom(5).build(),
                MeterChannel.builder().id(3).idRoom(null).build()));
        when(roomDailyImportRepository.find(from, to)).thenReturn(List.of(
                new RoomDailyEnergy(5, LocalDate.of(2026, 12, 10), 9000),
                new RoomDailyEnergy(5, LocalDate.of(2026, 12, 11), 8000),
                new RoomDailyEnergy(5, LocalDate.of(2026, 12, 12), 1)));

        List<RoomDailyConsumption> result = service.findRoomDaily(from, to);

        assertThat(result).containsExactly(
                new RoomDailyConsumption(5, LocalDate.of(2026, 12, 10), 9000, RoomDailyConsumption.Source.CLOUD_IMPORT, false),
                new RoomDailyConsumption(5, LocalDate.of(2026, 12, 11), 8000, RoomDailyConsumption.Source.CLOUD_IMPORT, false),
                new RoomDailyConsumption(5, LocalDate.of(2026, 12, 12), 100, RoomDailyConsumption.Source.COLLECTOR, true),
                new RoomDailyConsumption(null, LocalDate.of(2026, 12, 12), 9, RoomDailyConsumption.Source.COLLECTOR, false));
    }

    @Test
    @DisplayName("pomiary w odcinku: pełne dni z danych dziennych, końcówki z godzin kolektora")
    void measuredBetween() {
        // 10.12 18:00 -> 12.12 06:00: pełny dzień 11.12 + 6 h 10.12 + 6 h 12.12
        when(meterReadingRepository.findFirstHourEpoch()).thenReturn(Optional.of(epoch("2026-12-01T00:00")));
        when(meterReadingRepository.findHourly(epoch("2026-12-11T00:00"), epoch("2026-12-12T00:00")))
                .thenReturn(List.of(new HourlyEnergy(1, epoch("2026-12-11T10:00"), 9000, false)));
        when(meterReadingRepository.findHourly(epoch("2026-12-10T18:00"), epoch("2026-12-11T00:00")))
                .thenReturn(List.of(new HourlyEnergy(1, epoch("2026-12-10T19:00"), 600, false)));
        when(meterReadingRepository.findHourly(epoch("2026-12-12T00:00"), epoch("2026-12-12T06:00")))
                .thenReturn(List.of());
        when(meterChannelRepository.findAll()).thenReturn(List.of(MeterChannel.builder().id(1).idRoom(5).build()));
        when(roomDailyImportRepository.find(any(), any())).thenReturn(List.of());

        MeasuredEnergy result = service.measuredBetween(epoch("2026-12-10T18:00"), epoch("2026-12-12T06:00"));

        assertThat(result.kwh()).isEqualTo(9.6);
        assertThat(result.complete()).isFalse(); // brak godzin z 12.12 rano
    }
}
