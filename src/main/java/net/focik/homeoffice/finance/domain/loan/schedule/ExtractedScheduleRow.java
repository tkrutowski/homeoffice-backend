package net.focik.homeoffice.finance.domain.loan.schedule;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Wiersz harmonogramu tak, jak odczytał go model - saldo w postaci z dokumentu (przed albo po racie). */
public record ExtractedScheduleRow(LocalDate date, BigDecimal amount, BigDecimal principal, BigDecimal interest,
                                   BigDecimal balance) {
}
