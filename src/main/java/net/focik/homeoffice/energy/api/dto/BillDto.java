package net.focik.homeoffice.energy.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Rachunek za prąd (kwoty netto/brutto w zł, ceny jednostkowe z 4 miejscami po przecinku). */
public record BillDto(Integer id, String number, LocalDate periodFrom, LocalDate periodTo, String tariffName, String ppe,
                      BigDecimal consumptionKwh, BigDecimal netTotal, BigDecimal vatTotal, BigDecimal grossTotal,
                      BigDecimal exciseAmount, BigDecimal annualKwh, BigDecimal priorPeriodKwh, String fileUrl, String note,
                      List<ReadingDto> readings, List<LineDto> lines) {

    public record ReadingDto(String meterNumber, String zone, LocalDate readingDate, BigDecimal previousKwh,
                             BigDecimal currentKwh, BigDecimal multiplier, BigDecimal quantityKwh, BigDecimal lossesKwh,
                             String method) {
    }

    /** category: SALE / DISTRIBUTION; unit: PER_KWH / PER_MONTH; zone: ALL / DAY / NIGHT. */
    public record LineDto(String category, String name, String zone, LocalDate lineDate, String unit,
                          BigDecimal quantity, BigDecimal unitPriceNet, BigDecimal netAmount, BigDecimal vatRate) {
    }
}
