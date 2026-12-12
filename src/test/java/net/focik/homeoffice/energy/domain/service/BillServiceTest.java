package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.exception.BillAlreadyExistException;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.domain.port.primary.FindConsumptionUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindTariffUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.BillExtractorPort;
import net.focik.homeoffice.energy.domain.port.secondary.BillRepository;
import net.focik.homeoffice.fileService.domain.port.primary.DeleteFileUseCase;
import net.focik.homeoffice.utils.share.Module;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("BillService - rachunki za prąd")
class BillServiceTest {

    @Mock private BillRepository billRepository;
    @Mock private BillExtractorPort billExtractorPort;
    @Mock private FindTariffUseCase findTariffUseCase;
    @Mock private FindConsumptionUseCase findConsumptionUseCase;
    @Mock private DeleteFileUseCase deleteFileUseCase;
    @InjectMocks private BillService service;

    @Test
    @DisplayName("porównanie z pomiarami: pełny okres -> niezmierzone i pokrycie; niepełny -> tylko suma")
    void comparison() {
        Bill bill = EneaBillFixture.bill();
        List<RoomDailyConsumption> days = new ArrayList<>();
        for (LocalDate d = bill.getPeriodFrom(); !d.isAfter(bill.getPeriodTo()); d = d.plusDays(1)) {
            days.add(new RoomDailyConsumption(1, d, 9000, RoomDailyConsumption.Source.CLOUD_IMPORT, false));
        }
        when(findConsumptionUseCase.findRoomDaily(bill.getPeriodFrom(), bill.getPeriodTo())).thenReturn(days);

        MeasuredComparison full = service.compare(bill);
        assertThat(full.days()).isEqualTo(61);
        assertThat(full.measuredKwh()).isEqualTo(549.0);
        assertThat(full.unmeasuredKwh()).isEqualTo(123.0);
        assertThat(full.coveragePercent()).isEqualTo(81.7);

        when(findConsumptionUseCase.findRoomDaily(any(), any())).thenReturn(days.subList(0, 10));
        MeasuredComparison partial = service.compare(bill);
        assertThat(partial.unmeasuredKwh()).isNull();
        assertThat(partial.daysWithData()).isEqualTo(10);
    }

    @Test
    @DisplayName("odczyt PDF: podgląd z kontrolą i uwagami modelu, nic nie zapisane")
    void parse() {
        when(billExtractorPort.extract(any())).thenReturn(new ParsedBill(EneaBillFixture.bill(), List.of("Nieczytelna data")));
        when(billRepository.findAll()).thenReturn(List.of());
        when(findTariffUseCase.findValidAt(any(), any())).thenReturn(Optional.empty());

        BillAnalysis analysis = service.parseBill(new BillDocument(new byte[]{1}, "application/pdf", "f.pdf"));

        assertThat(analysis.notes()).containsExactly("Nieczytelna data");
        assertThat(analysis.checks()).isNotEmpty();
        verify(billRepository, never()).save(any());
    }

    @Test
    @DisplayName("rachunek za ten sam okres - 409; zły okres - 400")
    void validation() {
        when(billRepository.findAll()).thenReturn(List.of(EneaBillFixture.bill().toBuilder().id(1).build()));
        assertThatThrownBy(() -> service.addBill(EneaBillFixture.bill())).isInstanceOf(BillAlreadyExistException.class);
        assertThatThrownBy(() -> service.addBill(EneaBillFixture.bill().toBuilder().periodTo(LocalDate.of(2026, 1, 1)).build()))
                .isInstanceOf(EnergyNotValidException.class);
    }

    @Test
    @DisplayName("usunięcie rachunku usuwa też plik PDF z S3")
    void deleteRemovesFile() {
        when(billRepository.findById(3)).thenReturn(Optional.of(EneaBillFixture.bill().toBuilder().id(3)
                .fileUrl("https://bucket/homeoffice/energy/bills/abc-faktura.pdf").build()));

        service.deleteBill(3);

        verify(billRepository).delete(3);
        verify(deleteFileUseCase).deleteFile(Module.ENERGY_BILLS, "abc-faktura.pdf");
    }
}
