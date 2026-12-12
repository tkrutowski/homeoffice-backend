package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.model.TariffSummary;
import net.focik.homeoffice.energy.domain.model.TariffZone;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static net.focik.homeoffice.energy.domain.service.EneaBillFixture.pln;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Strefy taryf, święta i ceny strefowe")
class TariffZoneScheduleTest {

    private final TariffZoneSchedule schedule = new TariffZoneSchedule(Set.of(13, 14, 22, 23, 0, 1, 2, 3, 4, 5));

    @Test
    @DisplayName("święta: Wielkanoc, poniedziałek wielkanocny, Boże Ciało, Wigilia (od 2025)")
    void holidays() {
        assertThat(PolishHolidays.easterSunday(2026)).isEqualTo(LocalDate.of(2026, 4, 5));
        assertThat(PolishHolidays.easterSunday(2027)).isEqualTo(LocalDate.of(2027, 3, 28));
        assertThat(PolishHolidays.isHoliday(LocalDate.of(2026, 4, 6))).isTrue();
        assertThat(PolishHolidays.isHoliday(LocalDate.of(2026, 6, 4))).isTrue();
        assertThat(PolishHolidays.isHoliday(LocalDate.of(2026, 12, 24))).isTrue();
        assertThat(PolishHolidays.isHoliday(LocalDate.of(2024, 12, 24))).isFalse();
        assertThat(PolishHolidays.isHoliday(LocalDate.of(2026, 12, 10))).isFalse();
    }

    @Test
    @DisplayName("G12w: szczyt pon.-pt. 6-21, taniej noce, weekendy i święta; G12: godziny z konfiguracji; G11: całodobowa")
    void zones() {
        assertThat(schedule.zone("G12w", LocalDateTime.parse("2026-12-10T12:00"))).isEqualTo(TariffZone.DAY);   // czwartek
        assertThat(schedule.zone("G12w", LocalDateTime.parse("2026-12-10T21:00"))).isEqualTo(TariffZone.NIGHT);
        assertThat(schedule.zone("G12w", LocalDateTime.parse("2026-12-12T12:00"))).isEqualTo(TariffZone.NIGHT); // sobota
        assertThat(schedule.zone("G12w", LocalDateTime.parse("2026-11-11T12:00"))).isEqualTo(TariffZone.NIGHT); // święto
        assertThat(schedule.zone("G12", LocalDateTime.parse("2026-12-10T13:30"))).isEqualTo(TariffZone.NIGHT);
        assertThat(schedule.zone("G12", LocalDateTime.parse("2026-12-10T15:00"))).isEqualTo(TariffZone.DAY);
        assertThat(schedule.zone("G12", LocalDateTime.parse("2026-12-12T12:00"))).isEqualTo(TariffZone.DAY);
        assertThat(schedule.zone("G11", LocalDateTime.parse("2026-12-10T03:00"))).isEqualTo(TariffZone.ALL);
    }

    @Test
    @DisplayName("ceny strefowe G12 z oficjalnych stawek: 1,1123 / 0,5863 zł brutto, opłaty stałe 47,49 zł")
    void zonedSummary() {
        TariffSummary g12 = TariffService.summary(EneaTariffsFixture.g12(), List.of());
        assertThat(g12.marginalGrossPerKwh()).isEqualTo(pln("1.1123"));
        assertThat(g12.nightGrossPerKwh()).isEqualTo(pln("0.5863"));
        assertThat(g12.fixedGrossPerMonth()).isEqualTo(pln("47.49"));
        TariffSummary g12w = TariffService.summary(EneaTariffsFixture.g12w(), List.of());
        assertThat(g12w.marginalGrossPerKwh()).isEqualTo(pln("1.1937"));
        assertThat(g12w.nightGrossPerKwh()).isEqualTo(pln("0.5858"));
        assertThat(g12w.fixedGrossPerMonth()).isEqualTo(pln("61.84"));
        TariffSummary g11 = TariffService.summary(EneaTariffsFixture.g11(), List.of());
        assertThat(g11.marginalGrossPerKwh()).isEqualTo(pln("0.9743"));
        assertThat(g11.nightGrossPerKwh()).isNull();
    }
}
