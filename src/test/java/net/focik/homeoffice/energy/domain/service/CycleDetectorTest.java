package net.focik.homeoffice.energy.domain.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("CycleDetector - cykle pracy z mocy")
class CycleDetectorTest {

    private static final long M = 60_000;

    @Test
    @DisplayName("pralka z przerwą 3 min w środku: jeden cykl, energia z licznika, koniec w chwili spadku")
    void washerWithPause() {
        CycleDetector d = new CycleDetector();
        assertThat(d.update(0, 2000, 100.0, 15)).isInstanceOf(CycleDetector.None.class);
        assertThat(d.update(2 * M, 1800, 150.0, 15)).isEqualTo(new CycleDetector.Started(0));
        assertThat(d.running(160.0)).containsExactly(0, 60);
        d.update(30 * M, 5, 400.0, 15);                       // przerwa (namaczanie)
        d.update(33 * M, 5, 400.1, 15);
        d.update(34 * M, 500, 400.2, 15);                     // znów pracuje
        d.update(60 * M, 3, 900.0, 15);                       // koniec pracy
        assertThat(d.update(63 * M, 2, 900.2, 15)).isInstanceOf(CycleDetector.None.class);
        assertThat(d.update(66 * M, 2, 900.3, 15)).isEqualTo(new CycleDetector.Ended(0, 60 * M, 800.0, 2000));
        assertThat(d.running(900.3)).isNull();
    }

    @Test
    @DisplayName("krótki skok poniżej minuty to nie cykl")
    void blip() {
        CycleDetector d = new CycleDetector();
        d.update(0, 2000, 1.0, 15);
        d.update(20_000, 0, 1.5, 15);
        assertThat(d.update(20_000 + 6 * M, 0, 1.5, 15)).isInstanceOf(CycleDetector.None.class);
    }

    @Test
    @DisplayName("urządzenie pracujące stale (> 12 h) porzucone bez zapisu")
    void alwaysOn() {
        CycleDetector d = new CycleDetector();
        d.update(0, 35, 1.0, 15);
        d.update(2 * M, 35, 2.0, 15);
        d.update(13 * 60 * M, 35, 500.0, 15);
        assertThat(d.running(500.0)).isNull();
    }

    @Test
    @DisplayName("cykl poniżej minimalnej energii (doładowanie stacji odkurzacza) - bez startu i bez końca")
    void belowMinEnergy() {
        CycleDetector d = new CycleDetector(5);
        d.update(0, 30, 100.0, 15);
        assertThat(d.update(2 * M, 30, 101.0, 15)).isInstanceOf(CycleDetector.None.class);
        assertThat(d.running(101.0)).isNull();
        d.update(3 * M, 2, 101.5, 15);
        assertThat(d.update(9 * M, 2, 101.5, 15)).isInstanceOf(CycleDetector.None.class);
    }

    @Test
    @DisplayName("start dopiero po przekroczeniu minimalnej energii, koniec zapisany")
    void startAfterMinEnergy() {
        CycleDetector d = new CycleDetector(5);
        d.update(0, 60, 100.0, 15);
        assertThat(d.update(2 * M, 60, 102.0, 15)).isInstanceOf(CycleDetector.None.class);
        assertThat(d.update(6 * M, 60, 106.0, 15)).isEqualTo(new CycleDetector.Started(0));
        d.update(7 * M, 2, 107.0, 15);
        assertThat(d.update(13 * M, 2, 107.0, 15)).isEqualTo(new CycleDetector.Ended(0, 7 * M, 7.0, 60));
    }
}
