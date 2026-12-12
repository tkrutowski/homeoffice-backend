package net.focik.homeoffice.energy.api.mapper;

import net.focik.homeoffice.energy.api.dto.BillAnalysisDto;
import net.focik.homeoffice.energy.api.dto.BillDto;
import net.focik.homeoffice.energy.api.dto.TariffDto;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.*;
import org.javamoney.moneta.Money;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
public class ApiEnergyBillMapper {

    private static final String PLN = "PLN";

    public TariffDto toDto(TariffSummary summary) {
        Tariff t = summary.tariff();
        List<TariffDto.TariffComponentDto> components = t.getComponents().stream()
                .map(c -> new TariffDto.TariffComponentDto(c.getId(), c.getName(), name(c.getCategory()), name(c.getBilling()),
                        name(c.getZone()), number(c.getNetPrice()), c.getVatRate(), c.getNote(), c.getSortOrder()))
                .toList();
        return new TariffDto(t.getId(), t.getName(), t.getValidFrom(), summary.validTo(), t.getNote(), components,
                number(summary.marginalNetPerKwh()), number(summary.marginalGrossPerKwh()),
                number(summary.fixedNetPerMonth()), number(summary.fixedGrossPerMonth()),
                number(summary.nightNetPerKwh()), number(summary.nightGrossPerKwh()));
    }

    public Tariff toDomain(TariffDto dto, Integer id) {
        List<TariffComponent> components = new ArrayList<>();
        for (TariffDto.TariffComponentDto c : Optional.ofNullable(dto.components()).orElse(List.of())) {
            components.add(TariffComponent.builder()
                    .name(c.name())
                    .category(parse(EnergyCategory.class, c.category(), "kategoria"))
                    .billing(parse(BillingUnit.class, c.billing(), "rozliczenie"))
                    .zone(parse(TariffZone.class, c.zone(), "strefa"))
                    .netPrice(money(c.netPrice()))
                    .vatRate(c.vatRate())
                    .note(c.note())
                    .sortOrder(c.sortOrder())
                    .build());
        }
        return Tariff.builder().id(id).name(dto.name()).validFrom(dto.validFrom()).note(dto.note()).components(components).build();
    }

    public BillAnalysisDto toDto(BillAnalysis analysis) {
        return new BillAnalysisDto(toDto(analysis.bill()), analysis.checks(), analysis.comparison(), analysis.notes());
    }

    public BillDto toDto(Bill b) {
        List<BillDto.ReadingDto> readings = b.getReadings().stream()
                .map(r -> new BillDto.ReadingDto(r.getMeterNumber(), name(r.getZone()), r.getReadingDate(), r.getPreviousKwh(),
                        r.getCurrentKwh(), r.getMultiplier(), r.getQuantityKwh(), r.getLossesKwh(), r.getMethod()))
                .toList();
        List<BillDto.LineDto> lines = b.getLines().stream()
                .map(l -> new BillDto.LineDto(name(l.getCategory()), l.getName(), name(l.getZone()), l.getLineDate(), name(l.getUnit()),
                        l.getQuantity(), number(l.getUnitPriceNet()), number(l.getNetAmount()), l.getVatRate()))
                .toList();
        return new BillDto(b.getId(), b.getNumber(), b.getPeriodFrom(), b.getPeriodTo(), b.getTariffName(), b.getPpe(),
                b.getConsumptionKwh(), number(b.getNetTotal()), number(b.getVatTotal()), number(b.getGrossTotal()),
                number(b.getExciseAmount()), b.getAnnualKwh(), b.getPriorPeriodKwh(), b.getFileUrl(), b.getNote(), readings, lines);
    }

    public Bill toDomain(BillDto dto, Integer id) {
        List<BillReading> readings = new ArrayList<>();
        for (BillDto.ReadingDto r : Optional.ofNullable(dto.readings()).orElse(List.of())) {
            readings.add(BillReading.builder().meterNumber(r.meterNumber()).zone(parse(TariffZone.class, r.zone(), "strefa"))
                    .readingDate(r.readingDate()).previousKwh(r.previousKwh()).currentKwh(r.currentKwh())
                    .multiplier(r.multiplier()).quantityKwh(r.quantityKwh()).lossesKwh(r.lossesKwh()).method(r.method()).build());
        }
        List<BillLine> lines = new ArrayList<>();
        for (BillDto.LineDto l : Optional.ofNullable(dto.lines()).orElse(List.of())) {
            lines.add(BillLine.builder().category(parse(EnergyCategory.class, l.category(), "kategoria")).name(l.name())
                    .zone(parse(TariffZone.class, l.zone(), "strefa")).lineDate(l.lineDate())
                    .unit(parse(BillingUnit.class, l.unit(), "jednostka")).quantity(l.quantity())
                    .unitPriceNet(money(l.unitPriceNet())).netAmount(money(l.netAmount())).vatRate(l.vatRate()).build());
        }
        return Bill.builder().id(id).number(dto.number()).periodFrom(dto.periodFrom()).periodTo(dto.periodTo())
                .tariffName(dto.tariffName()).ppe(dto.ppe()).consumptionKwh(dto.consumptionKwh())
                .netTotal(money(dto.netTotal())).vatTotal(money(dto.vatTotal())).grossTotal(money(dto.grossTotal()))
                .exciseAmount(money(dto.exciseAmount())).annualKwh(dto.annualKwh()).priorPeriodKwh(dto.priorPeriodKwh())
                .fileUrl(dto.fileUrl()).note(dto.note()).readings(readings).lines(lines).build();
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new EnergyNotValidException("Nieznana wartość pola " + field + ": " + value);
        }
    }

    private static String name(Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static BigDecimal number(Money money) {
        return money == null ? null : money.getNumberStripped();
    }

    private static Money money(BigDecimal value) {
        return value == null ? null : Money.of(value, PLN);
    }
}
