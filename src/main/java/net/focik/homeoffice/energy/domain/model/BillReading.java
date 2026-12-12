package net.focik.homeoffice.energy.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Odczyt licznika z rachunku: wskazanie poprzednie i bieżące, mnożna, ilość (kWh), straty, sposób odczytu. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BillReading {
    private Integer id;
    private String meterNumber;
    private TariffZone zone;
    private LocalDate readingDate;
    private BigDecimal previousKwh;
    private BigDecimal currentKwh;
    private BigDecimal multiplier;
    private BigDecimal quantityKwh;
    private BigDecimal lossesKwh;
    /** Np. „Zdalny”, „Fizyczny”, „Szacowany”. */
    private String method;
}
