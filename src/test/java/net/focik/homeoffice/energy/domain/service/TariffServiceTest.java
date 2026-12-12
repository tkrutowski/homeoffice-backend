package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.exception.TariffAlreadyExistException;
import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.domain.port.secondary.BillRepository;
import net.focik.homeoffice.energy.domain.port.secondary.TariffRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static net.focik.homeoffice.energy.domain.service.EneaBillFixture.pln;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("TariffService - cennik w wersjach")
class TariffServiceTest {

    @Mock private TariffRepository tariffRepository;
    @Mock private BillRepository billRepository;
    @InjectMocks private TariffService service;

    @Test
    @DisplayName("cennik z rachunku: ceny ostatniego podokresu, od 01.10 (dzień po 30.09), cena krańcowa 0,9743 zł brutto")
    void fromBill() {
        Bill bill = EneaBillFixture.bill().toBuilder().id(5).build();
        when(billRepository.findById(5)).thenReturn(Optional.of(bill));
        when(tariffRepository.findAll()).thenReturn(List.of());
        when(tariffRepository.save(any())).thenAnswer(inv -> ((Tariff) inv.getArgument(0)).toBuilder().id(1).build());

        TariffSummary summary = service.createFromBill(5, null);

        assertThat(summary.tariff().getName()).isEqualTo("G11");
        assertThat(summary.tariff().getValidFrom()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(summary.tariff().getComponents()).hasSize(8);
        assertThat(summary.marginalNetPerKwh()).isEqualTo(pln("0.7921"));
        assertThat(summary.marginalGrossPerKwh()).isEqualTo(pln("0.9743"));
        assertThat(summary.fixedNetPerMonth()).isEqualTo(pln("34.46"));
        assertThat(summary.fixedGrossPerMonth()).isEqualTo(pln("42.39"));
    }

    @Test
    @DisplayName("wersja obowiązująca w dniu i data końca z następnej wersji")
    void validAt() {
        Tariff older = Tariff.builder().id(1).name("G11").validFrom(LocalDate.of(2026, 1, 1)).build();
        Tariff newer = Tariff.builder().id(2).name("G11").validFrom(LocalDate.of(2026, 10, 1)).build();
        when(tariffRepository.findAll()).thenReturn(List.of(older, newer));

        assertThat(service.findValidAt("g11", LocalDate.of(2026, 9, 30))).hasValueSatisfying(s -> {
            assertThat(s.tariff().getId()).isEqualTo(1);
            assertThat(s.validTo()).isEqualTo(LocalDate.of(2026, 9, 30));
        });
        assertThat(service.findValidAt("G11", LocalDate.of(2026, 11, 11))).hasValueSatisfying(s -> assertThat(s.validTo()).isNull());
        assertThat(service.findValidAt("G11", LocalDate.of(2025, 12, 31))).isEmpty();
    }

    @Test
    @DisplayName("duplikat wersji (ta sama taryfa i data) - 409; brak składników - 400")
    void validation() {
        when(tariffRepository.findAll()).thenReturn(List.of(Tariff.builder().id(1).name("G11").validFrom(LocalDate.of(2026, 10, 1)).build()));
        TariffComponent component = TariffComponent.builder().name("Energia").category(EnergyCategory.SALE)
                .billing(BillingUnit.PER_KWH).netPrice(pln("0.5")).vatRate(new BigDecimal("23")).build();

        assertThatThrownBy(() -> service.addTariff(Tariff.builder().name("G11").validFrom(LocalDate.of(2026, 10, 1))
                .components(List.of(component)).build())).isInstanceOf(TariffAlreadyExistException.class);
        assertThatThrownBy(() -> service.addTariff(Tariff.builder().name("G11").validFrom(LocalDate.of(2026, 12, 1)).build()))
                .isInstanceOf(EnergyNotValidException.class);
    }
}
