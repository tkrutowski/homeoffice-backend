package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.domain.model.BillCheck.Level;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static net.focik.homeoffice.energy.domain.service.EneaBillFixture.pln;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("BillValidator - kontrola rachunku za prąd")
class BillValidatorTest {

    private static Tariff tariffWithSubscription(String subscriptionPrice) {
        Bill bill = EneaBillFixture.bill();
        Tariff tariff = TariffService.summary(Tariff.builder().name("G11").validFrom(LocalDate.of(2026, 1, 1)).build(), List.of()).tariff();
        bill.getLines().stream().filter(l -> l.getLineDate().equals(EneaBillFixture.NOV11)).forEach(l -> tariff.getComponents().add(
                TariffComponent.builder().name(l.getName()).category(l.getCategory()).billing(l.getUnit()).zone(TariffZone.ALL)
                        .netPrice(l.getName().equals("Opłata abonamentowa") ? pln(subscriptionPrice) : l.getUnitPriceNet())
                        .vatRate(new BigDecimal("23")).build()));
        return tariff;
    }

    @Test
    @DisplayName("prawdziwy rachunek Enea: wszystko się zgadza, informacja r/r")
    void realBillIsConsistent() {
        List<BillCheck> checks = BillValidator.check(EneaBillFixture.bill(), day -> Optional.of(tariffWithSubscription("0.0000")));

        assertThat(checks).extracting(BillCheck::level).doesNotContain(Level.WARNING);
        assertThat(checks).extracting(BillCheck::message).contains(
                "Ilość × cena zgadza się w 13 pozycjach",
                "Różnice wskazań licznika = zużycie 672 kWh",
                "Suma pozycji = 601,22 zł netto",
                "Ceny zgodne z cennikiem w 13 pozycjach",
                "Rok temu w tym okresie 692 kWh (-3%)");
    }

    @Test
    @DisplayName("cena inna niż w cenniku (abonament 0 zł vs 1,92 zł) - ostrzeżenie z obiema cenami")
    void priceDifferentFromTariff() {
        List<BillCheck> checks = BillValidator.check(EneaBillFixture.bill(), day -> Optional.of(tariffWithSubscription("1.9200")));

        assertThat(checks).filteredOn(c -> c.level() == Level.WARNING).singleElement()
                .extracting(BillCheck::message).asString()
                .contains("Opłata abonamentowa (11.11.2026)", "0,0000", "1,9200");
    }

    @Test
    @DisplayName("błędna kwota pozycji, błędny odczyt i suma - ostrzeżenia; brak cennika - informacja")
    void errorsDetected() {
        Bill bill = EneaBillFixture.bill();
        bill.getLines().getFirst().setNetAmount(pln("108.60"));
        bill.getReadings().getFirst().setCurrentKwh(new BigDecimal("12.521")); // źle odczytana kropka tysięcy

        List<BillCheck> checks = BillValidator.check(bill, day -> Optional.empty());

        assertThat(checks).filteredOn(c -> c.level() == Level.WARNING).extracting(BillCheck::message).anySatisfy(m ->
                assertThat(m).contains("Energia elektryczna czynna (30.09.2026)", "108,65", "108,60"));
        assertThat(checks).filteredOn(c -> c.level() == Level.WARNING).extracting(BillCheck::message)
                .anySatisfy(m -> assertThat(m).startsWith("Odczyt 30.09.2026"))
                .anySatisfy(m -> assertThat(m).startsWith("Suma pozycji 601,17"));
        assertThat(checks).extracting(BillCheck::message).contains("Brak cennika na okres rachunku - możesz go utworzyć z tego rachunku");
    }
}
