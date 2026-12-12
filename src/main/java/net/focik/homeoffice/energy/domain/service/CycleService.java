package net.focik.homeoffice.energy.domain.service;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.EnergyCycle;
import net.focik.homeoffice.energy.domain.port.primary.FindCycleUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.EnergyCycleRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CycleService implements FindCycleUseCase {

    static final int MAX_DAYS = 400;
    private static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");

    private final EnergyCycleRepository energyCycleRepository;

    @Override
    public List<EnergyCycle> findCycles(LocalDate from, LocalDate to, Integer idMeterChannel) {
        if (from == null || to == null) {
            throw new EnergyNotValidException("Podaj zakres dat (from, to)");
        }
        if (to.isBefore(from)) {
            throw new EnergyNotValidException("Data końcowa jest przed początkową");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
            throw new EnergyNotValidException("Zakres może mieć najwyżej " + MAX_DAYS + " dni");
        }
        return energyCycleRepository.find(from.atStartOfDay(ZONE).toEpochSecond(),
                to.plusDays(1).atStartOfDay(ZONE).toEpochSecond(), idMeterChannel);
    }
}
