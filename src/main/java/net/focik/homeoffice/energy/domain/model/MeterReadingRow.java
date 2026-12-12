package net.focik.homeoffice.energy.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Odczyt licznika na liście: ręczny ({@code MANUAL}, ma {@code id}) albo z rachunku ({@code BILL}, ma {@code idBill},
 * tylko do odczytu - zmienia się go razem z rachunkiem).
 */
public record MeterReadingRow(Integer id, LocalDate readingDate, LocalTime readingTime, BigDecimal valueKwh,
                              Source source, Integer idBill, String note) {

    public enum Source { MANUAL, BILL }
}
