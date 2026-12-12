package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.model.HourlyEnergy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@DisplayName("EnergySplitter - rozkład energii na godziny")
class EnergySplitterTest {

    private static final long H = 3600;
    private static final long DAY = 1_797_000_000L / H * H; // pełna godzina UTC

    @Test
    @DisplayName("5 minut w jednej godzinie - cała energia w tej godzinie")
    void withinOneHour() {
        List<HourlyEnergy> result = EnergySplitter.split(1, DAY + 600, DAY + 900, 12.5, false);
        assertThat(result).containsExactly(new HourlyEnergy(1, DAY, 12.5, false));
    }

    @Test
    @DisplayName("odcinek przez granicę godziny - proporcjonalnie do czasu")
    void acrossHourBoundary() {
        List<HourlyEnergy> result = EnergySplitter.split(1, DAY + H - 120, DAY + H + 180, 10, false);
        assertThat(result).extracting(HourlyEnergy::hourStartEpoch).containsExactly(DAY, DAY + H);
        assertThat(result.get(0).energyWh()).isEqualTo(4.0);
        assertThat(result.get(1).energyWh()).isEqualTo(6.0);
    }

    @Test
    @DisplayName("noc 23:00-6:00 (7 h) - równo po godzinie, suma dokładna, oznaczone jako szacunek")
    void nightGap() {
        List<HourlyEnergy> result = EnergySplitter.split(7, DAY, DAY + 7 * H, 800, true);
        assertThat(result).hasSize(7).allMatch(HourlyEnergy::estimated);
        assertThat(result.stream().mapToDouble(HourlyEnergy::energyWh).sum()).isCloseTo(800, within(0.0005));
        assertThat(result.getFirst().energyWh()).isCloseTo(114.286, within(0.001));
    }

    @Test
    @DisplayName("zero energii albo pusty odcinek - nic")
    void nothing() {
        assertThat(EnergySplitter.split(1, DAY, DAY + 300, 0, false)).isEmpty();
        assertThat(EnergySplitter.split(1, DAY, DAY, 5, false)).isEmpty();
    }
}
