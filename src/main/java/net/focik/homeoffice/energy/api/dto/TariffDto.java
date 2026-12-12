package net.focik.homeoffice.energy.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Wersja cennika. {@code validTo} i ceny wyliczone ({@code marginal*}, {@code fixed*}) są tylko do odczytu.
 *
 * @param marginalGrossPerKwh suma składników za kWh brutto (strefa całodobowa) - koszt kolejnej kWh
 * @param fixedGrossPerMonth  suma opłat stałych brutto za miesiąc
 * @param nightGrossPerKwh    taryfa strefowa: strefa nocna / pozaszczytowa brutto ({@code marginal*} = dzienna / szczytowa); całodobowa: {@code null}
 */
public record TariffDto(Integer id, String name, LocalDate validFrom, LocalDate validTo, String note,
                        List<TariffComponentDto> components,
                        BigDecimal marginalNetPerKwh, BigDecimal marginalGrossPerKwh,
                        BigDecimal fixedNetPerMonth, BigDecimal fixedGrossPerMonth,
                        BigDecimal nightNetPerKwh, BigDecimal nightGrossPerKwh) {

    /** category: SALE / DISTRIBUTION; billing: PER_KWH / PER_MONTH; zone: ALL / DAY / NIGHT (null = ALL). */
    public record TariffComponentDto(Integer id, String name, String category, String billing, String zone,
                                     BigDecimal netPrice, BigDecimal vatRate, String note, Integer sortOrder) {
    }
}
