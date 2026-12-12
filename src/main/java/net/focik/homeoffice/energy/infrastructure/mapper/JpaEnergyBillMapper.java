package net.focik.homeoffice.energy.infrastructure.mapper;

import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.infrastructure.dto.*;
import org.javamoney.moneta.Money;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;

/** Cennik i rachunki: domena (Money) <-> encje JPA (BigDecimal), ręcznie - bez ModelMappera. */
@Component
public class JpaEnergyBillMapper {

    private static final String PLN = "PLN";

    public TariffDbDto toDto(Tariff tariff) {
        TariffDbDto dto = TariffDbDto.builder().id(tariff.getId()).name(tariff.getName()).validFrom(tariff.getValidFrom())
                .note(tariff.getNote()).components(new ArrayList<>()).build();
        tariff.getComponents().forEach(c -> dto.getComponents().add(TariffComponentDbDto.builder()
                .id(c.getId()).name(c.getName()).category(c.getCategory()).billing(c.getBilling()).zone(c.getZone())
                .netPrice(number(c.getNetPrice())).vatRate(c.getVatRate()).note(c.getNote()).sortOrder(c.getSortOrder())
                .build()));
        return dto;
    }

    public Tariff toDomain(TariffDbDto dto) {
        Tariff tariff = Tariff.builder().id(dto.getId()).name(dto.getName()).validFrom(dto.getValidFrom()).note(dto.getNote())
                .components(new ArrayList<>()).build();
        dto.getComponents().forEach(c -> tariff.getComponents().add(TariffComponent.builder()
                .id(c.getId()).name(c.getName()).category(c.getCategory()).billing(c.getBilling()).zone(c.getZone())
                .netPrice(money(c.getNetPrice())).vatRate(c.getVatRate()).note(c.getNote()).sortOrder(c.getSortOrder())
                .build()));
        return tariff;
    }

    public BillDbDto toDto(Bill bill) {
        BillDbDto dto = BillDbDto.builder().id(bill.getId()).number(bill.getNumber()).periodFrom(bill.getPeriodFrom())
                .periodTo(bill.getPeriodTo()).tariffName(bill.getTariffName()).ppe(bill.getPpe())
                .consumptionKwh(bill.getConsumptionKwh()).netTotal(number(bill.getNetTotal())).vatTotal(number(bill.getVatTotal()))
                .grossTotal(number(bill.getGrossTotal())).exciseAmount(number(bill.getExciseAmount()))
                .annualKwh(bill.getAnnualKwh()).priorPeriodKwh(bill.getPriorPeriodKwh()).fileUrl(bill.getFileUrl())
                .note(bill.getNote()).readings(new ArrayList<>()).lines(new ArrayList<>()).build();
        bill.getReadings().forEach(r -> dto.getReadings().add(BillReadingDbDto.builder()
                .id(r.getId()).meterNumber(r.getMeterNumber()).zone(r.getZone()).readingDate(r.getReadingDate())
                .previousKwh(r.getPreviousKwh()).currentKwh(r.getCurrentKwh()).multiplier(r.getMultiplier())
                .quantityKwh(r.getQuantityKwh()).lossesKwh(r.getLossesKwh()).method(r.getMethod()).build()));
        bill.getLines().forEach(l -> dto.getLines().add(BillLineDbDto.builder()
                .id(l.getId()).category(l.getCategory()).name(l.getName()).zone(l.getZone()).lineDate(l.getLineDate())
                .unit(l.getUnit()).quantity(l.getQuantity()).unitPriceNet(number(l.getUnitPriceNet()))
                .netAmount(number(l.getNetAmount())).vatRate(l.getVatRate()).sortOrder(l.getSortOrder()).build()));
        return dto;
    }

    public Bill toDomain(BillDbDto dto) {
        Bill bill = Bill.builder().id(dto.getId()).number(dto.getNumber()).periodFrom(dto.getPeriodFrom())
                .periodTo(dto.getPeriodTo()).tariffName(dto.getTariffName()).ppe(dto.getPpe())
                .consumptionKwh(dto.getConsumptionKwh()).netTotal(money(dto.getNetTotal())).vatTotal(money(dto.getVatTotal()))
                .grossTotal(money(dto.getGrossTotal())).exciseAmount(money(dto.getExciseAmount()))
                .annualKwh(dto.getAnnualKwh()).priorPeriodKwh(dto.getPriorPeriodKwh()).fileUrl(dto.getFileUrl())
                .note(dto.getNote()).readings(new ArrayList<>()).lines(new ArrayList<>()).build();
        dto.getReadings().forEach(r -> bill.getReadings().add(BillReading.builder()
                .id(r.getId()).meterNumber(r.getMeterNumber()).zone(r.getZone()).readingDate(r.getReadingDate())
                .previousKwh(r.getPreviousKwh()).currentKwh(r.getCurrentKwh()).multiplier(r.getMultiplier())
                .quantityKwh(r.getQuantityKwh()).lossesKwh(r.getLossesKwh()).method(r.getMethod()).build()));
        dto.getLines().forEach(l -> bill.getLines().add(BillLine.builder()
                .id(l.getId()).category(l.getCategory()).name(l.getName()).zone(l.getZone()).lineDate(l.getLineDate())
                .unit(l.getUnit()).quantity(l.getQuantity()).unitPriceNet(money(l.getUnitPriceNet()))
                .netAmount(money(l.getNetAmount())).vatRate(l.getVatRate()).sortOrder(l.getSortOrder()).build()));
        return bill;
    }

    private static BigDecimal number(Money money) {
        return money == null ? null : money.getNumberStripped();
    }

    private static Money money(BigDecimal value) {
        return value == null ? null : Money.of(value, PLN);
    }
}
