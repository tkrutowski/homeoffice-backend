package net.focik.homeoffice.energy.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/** Ręczny odczyt głównego licznika. {@code readingTime == null} = koniec dnia (jak odczyty z rachunków). */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class ManualMeterReading {
    private Integer id;
    private LocalDate readingDate;
    private LocalTime readingTime;
    private BigDecimal valueKwh;
    private String note;
}
