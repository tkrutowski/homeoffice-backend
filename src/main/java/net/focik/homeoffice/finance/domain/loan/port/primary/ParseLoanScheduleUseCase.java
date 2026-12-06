package net.focik.homeoffice.finance.domain.loan.port.primary;

import net.focik.homeoffice.finance.domain.loan.schedule.ParsedLoanSchedule;
import net.focik.homeoffice.finance.domain.loan.schedule.ScheduleDocument;

import java.math.BigDecimal;
import java.util.List;

public interface ParseLoanScheduleUseCase {
    /**
     * Odczytuje harmonogram z banku (nic nie zapisuje).
     *
     * @param expectedPrincipal kapitał do spłaty wg formularza (kwota + prowizja w ratach), null = bez tej kontroli
     */
    ParsedLoanSchedule parseSchedule(List<ScheduleDocument> documents, BigDecimal expectedPrincipal);
}
