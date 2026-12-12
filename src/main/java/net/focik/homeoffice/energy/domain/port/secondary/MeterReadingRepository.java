package net.focik.homeoffice.energy.domain.port.secondary;

import net.focik.homeoffice.energy.domain.model.HourlyEnergy;

import java.util.List;
import java.util.Optional;

/** Zapis odczytów licznika i historii godzinowej. */
public interface MeterReadingRepository {

    /**
     * Atomowo dodaje energię do godzin (sumuje z tym, co już jest) i zapisuje nowy punkt odniesienia licznika -
     * tak, żeby awaria między tymi krokami nie policzyła energii dwa razy ani jej nie zgubiła.
     */
    void record(Integer idMeterChannel, double energyTotalWh, long readingEpoch, List<HourlyEnergy> energy);

    /** Historia godzinowa wszystkich kanałów z godzin {@code [fromEpoch, toEpoch)}. */
    List<HourlyEnergy> findHourly(long fromEpoch, long toEpoch);

    /** Historia godzinowa jednego kanału z godzin {@code [fromEpoch, toEpoch)}. */
    List<HourlyEnergy> findHourly(long fromEpoch, long toEpoch, int idMeterChannel);

    /** Pierwsza godzina z danymi kolektora (start zbierania historii); pusty, gdy jeszcze nic nie zebrano. */
    Optional<Long> findFirstHourEpoch();
}
