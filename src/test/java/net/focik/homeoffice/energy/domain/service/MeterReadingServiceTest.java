package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.domain.model.MeterReadingRow.Source;
import net.focik.homeoffice.energy.domain.port.primary.FindConsumptionUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.BillRepository;
import net.focik.homeoffice.energy.domain.port.secondary.ManualReadingRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("MeterReadingService - odczyty licznika")
class MeterReadingServiceTest {

    @Mock private ManualReadingRepository manualReadingRepository;
    @Mock private BillRepository billRepository;
    @Mock private FindConsumptionUseCase findConsumptionUseCase;
    @InjectMocks private MeterReadingService service;

    private static ManualMeterReading manual(int id, String date, String time, String value) {
        return ManualMeterReading.builder().id(id).readingDate(LocalDate.parse(date))
                .readingTime(time == null ? null : LocalTime.parse(time)).valueKwh(new BigDecimal(value)).build();
    }

    @Test
    @DisplayName("lista: odczyty z rachunku (z punktem startowym okresu) + ręczne, w kolejności czasu")
    void rows() {
        when(billRepository.findAll()).thenReturn(List.of(EneaBillFixture.bill().toBuilder().id(7).build()));
        when(manualReadingRepository.findAll()).thenReturn(List.of(manual(1, "2026-12-10", "18:30", "13331")));

        List<MeterReadingRow> rows = service.findReadings(null, null);

        assertThat(rows).extracting(r -> r.valueKwh().intValue()).containsExactly(12305, 12521, 12977, 13331);
        assertThat(rows.getFirst().readingDate()).isEqualTo(LocalDate.of(2026, 9, 11));
        assertThat(rows.getFirst().source()).isEqualTo(Source.BILL);
        assertThat(rows.getLast().source()).isEqualTo(Source.MANUAL);
    }

    @Test
    @DisplayName("przedziały: zużycie, kWh/dzień i niezmierzone z pomiarów Shelly")
    void intervals() {
        when(billRepository.findAll()).thenReturn(List.of(EneaBillFixture.bill().toBuilder().id(7).build()));
        when(manualReadingRepository.findAll()).thenReturn(List.of());
        when(findConsumptionUseCase.measuredBetween(anyLong(), anyLong())).thenReturn(new MeasuredEnergy(180, true));

        List<ReadingInterval> intervals = service.findIntervals(null, null);

        assertThat(intervals).hasSize(2);
        ReadingInterval first = intervals.getFirst();
        assertThat(first.usageKwh()).isEqualTo(216.0);
        assertThat(first.days()).isEqualTo(19.0);
        assertThat(first.unmeasuredKwh()).isEqualTo(36.0);
        assertThat(first.coveragePercent()).isEqualTo(83.3);
    }

    @Test
    @DisplayName("wskazanie mniejsze niż wcześniejsze albo większe niż późniejsze - 400 z datą")
    void monotonic() {
        when(billRepository.findAll()).thenReturn(List.of(EneaBillFixture.bill().toBuilder().id(7).build()));
        when(manualReadingRepository.findAll()).thenReturn(List.of());

        assertThatThrownBy(() -> service.addReading(manual(0, "2026-12-01", null, "12900")))
                .isInstanceOf(EnergyNotValidException.class).hasMessageContaining("2026-11-11");
        assertThatThrownBy(() -> service.addReading(manual(0, "2026-10-15", null, "13000")))
                .isInstanceOf(EnergyNotValidException.class).hasMessageContaining("późniejszym");
        assertThatThrownBy(() -> service.addReading(manual(0, "2099-01-01", null, "20000")))
                .isInstanceOf(EnergyNotValidException.class);

        when(manualReadingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        assertThat(service.addReading(manual(0, "2026-12-01", "19:05", "13231")).getValueKwh()).isEqualByComparingTo("13231");
    }
}
