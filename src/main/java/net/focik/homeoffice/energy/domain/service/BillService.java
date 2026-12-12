package net.focik.homeoffice.energy.domain.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.audit.AuditAction;
import net.focik.homeoffice.audit.AuditLog;
import net.focik.homeoffice.energy.domain.exception.BillAlreadyExistException;
import net.focik.homeoffice.energy.domain.exception.BillNotFoundException;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.Bill;
import net.focik.homeoffice.energy.domain.model.BillAnalysis;
import net.focik.homeoffice.energy.domain.model.BillCheck;
import net.focik.homeoffice.energy.domain.model.BillDocument;
import net.focik.homeoffice.energy.domain.model.BillLine;
import net.focik.homeoffice.energy.domain.model.BillReading;
import net.focik.homeoffice.energy.domain.model.MeasuredComparison;
import net.focik.homeoffice.energy.domain.model.ParsedBill;
import net.focik.homeoffice.energy.domain.model.RoomDailyConsumption;
import net.focik.homeoffice.energy.domain.model.TariffSummary;
import net.focik.homeoffice.energy.domain.model.TariffZone;
import net.focik.homeoffice.energy.domain.port.primary.DeleteBillUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindBillUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindConsumptionUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindTariffUseCase;
import net.focik.homeoffice.energy.domain.port.primary.SaveBillUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.BillExtractorPort;
import net.focik.homeoffice.energy.domain.port.secondary.BillRepository;
import net.focik.homeoffice.fileService.domain.port.primary.DeleteFileUseCase;
import net.focik.homeoffice.utils.share.Module;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Rachunki za prąd - tylko do analizy (płatność obsługuje moduł Finanse - Opłaty). */
@Slf4j
@Service
@RequiredArgsConstructor
public class BillService implements FindBillUseCase, SaveBillUseCase, DeleteBillUseCase {

    static final long MAX_FILE_BYTES = 20 * 1024 * 1024;
    private static final int MAX_DAYS = 400;

    private final BillRepository billRepository;
    private final BillExtractorPort billExtractorPort;
    private final FindTariffUseCase findTariffUseCase;
    private final FindConsumptionUseCase findConsumptionUseCase;
    private final DeleteFileUseCase deleteFileUseCase;

    @Override
    public List<Bill> findAllBills() {
        return billRepository.findAll().stream()
                .sorted(Comparator.comparing(Bill::getPeriodFrom).reversed())
                .toList();
    }

    @Override
    public BillAnalysis analyzeBill(Integer id) {
        return analysis(get(id), List.of());
    }

    @Override
    public BillAnalysis parseBill(BillDocument document) {
        if (document == null || document.data() == null || document.data().length == 0) {
            throw new EnergyNotValidException("Wybierz plik rachunku (PDF albo zdjęcie)");
        }
        if (document.data().length > MAX_FILE_BYTES) {
            throw new EnergyNotValidException("Plik jest za duży (najwyżej 20 MB)");
        }
        ParsedBill parsed = billExtractorPort.extract(document);
        Bill bill = normalized(parsed.bill());
        validate(bill);
        return analysis(bill, parsed.notes());
    }

    @Override
    public BillAnalysis checkBill(Bill bill) {
        Bill normalized = normalized(bill);
        validate(normalized);
        return analysis(normalized, List.of());
    }

    @Override
    @AuditLog(action = AuditAction.CREATE, entityType = "EnergyBill")
    public BillAnalysis addBill(Bill bill) {
        Bill normalized = normalized(bill);
        normalized.setId(null);
        validate(normalized);
        requireUniquePeriod(normalized);
        Bill saved = billRepository.save(normalized);
        log.info("Added energy bill {}..{}: {} kWh, {} net", saved.getPeriodFrom(), saved.getPeriodTo(), saved.getConsumptionKwh(), saved.getNetTotal());
        return analysis(saved, List.of());
    }

    @Override
    @AuditLog(action = AuditAction.UPDATE, entityType = "EnergyBill")
    public BillAnalysis updateBill(Bill bill) {
        Bill existing = get(bill == null ? null : bill.getId());
        Bill normalized = normalized(bill);
        validate(normalized);
        requireUniquePeriod(normalized);
        Bill saved = billRepository.save(normalized);
        if (existing.getFileUrl() != null && !existing.getFileUrl().equals(saved.getFileUrl())) {
            deleteFile(existing.getFileUrl());
        }
        return analysis(saved, List.of());
    }

    @Override
    @AuditLog(action = AuditAction.DELETE, entityType = "EnergyBill")
    public void deleteBill(Integer id) {
        Bill existing = get(id);
        billRepository.delete(id);
        if (existing.getFileUrl() != null) {
            deleteFile(existing.getFileUrl());
        }
    }

    private BillAnalysis analysis(Bill bill, List<String> notes) {
        List<BillCheck> checks = new ArrayList<>();
        billRepository.findAll().stream()
                .filter(other -> !Objects.equals(other.getId(), bill.getId()))
                .filter(other -> overlaps(other, bill))
                .findFirst()
                .ifPresent(other -> checks.add(new BillCheck(BillCheck.Level.WARNING, "Okres nakłada się na zapisany rachunek "
                        + other.getPeriodFrom() + " – " + other.getPeriodTo())));
        String tariffName = bill.getTariffName() == null || bill.getTariffName().isBlank() ? "G11" : bill.getTariffName();
        checks.addAll(BillValidator.check(bill, day -> findTariffUseCase.findValidAt(tariffName, day).map(TariffSummary::tariff)));
        return new BillAnalysis(bill, checks, compare(bill), notes == null ? List.of() : notes);
    }

    /** Pomiary Shelly (kolektor + import z chmury) w dniach rachunku vs zużycie z rachunku. */
    MeasuredComparison compare(Bill bill) {
        if (bill.getPeriodFrom() == null || bill.getPeriodTo() == null || bill.getConsumptionKwh() == null
                || ChronoUnit.DAYS.between(bill.getPeriodFrom(), bill.getPeriodTo()) + 1 > MAX_DAYS) {
            return null;
        }
        List<RoomDailyConsumption> days = findConsumptionUseCase.findRoomDaily(bill.getPeriodFrom(), bill.getPeriodTo());
        if (days.isEmpty()) {
            return null;
        }
        double measuredKwh = days.stream().mapToDouble(RoomDailyConsumption::energyWh).sum() / 1000;
        int withData = (int) days.stream().map(RoomDailyConsumption::day).distinct().count();
        int total = (int) ChronoUnit.DAYS.between(bill.getPeriodFrom(), bill.getPeriodTo()) + 1;
        double billKwh = bill.getConsumptionKwh().doubleValue();
        boolean complete = withData >= total;
        return new MeasuredComparison(round1(measuredKwh),
                complete ? round1(billKwh - measuredKwh) : null,
                complete && billKwh > 0 ? round1(measuredKwh / billKwh * 100) : null,
                withData, total);
    }

    private Bill get(Integer id) {
        if (id == null) {
            throw new EnergyNotValidException("Brak id rachunku");
        }
        return billRepository.findById(id).orElseThrow(() -> new BillNotFoundException("Nie ma rachunku o id " + id));
    }

    private void requireUniquePeriod(Bill bill) {
        billRepository.findAll().stream()
                .filter(other -> !Objects.equals(other.getId(), bill.getId()))
                .filter(other -> other.getPeriodFrom().equals(bill.getPeriodFrom()) && other.getPeriodTo().equals(bill.getPeriodTo()))
                .findFirst()
                .ifPresent(other -> {
                    throw new BillAlreadyExistException("Rachunek za okres " + other.getPeriodFrom() + " – " + other.getPeriodTo() + " już jest");
                });
    }

    private static boolean overlaps(Bill a, Bill b) {
        return a.getPeriodFrom() != null && b.getPeriodFrom() != null && a.getPeriodTo() != null && b.getPeriodTo() != null
                && !a.getPeriodFrom().isAfter(b.getPeriodTo()) && !b.getPeriodFrom().isAfter(a.getPeriodTo());
    }

    /** Domyślne wartości (strefa całodobowa, mnożna 1, straty 0, kolejność) i przycięte teksty. */
    static Bill normalized(Bill bill) {
        if (bill == null) {
            throw new EnergyNotValidException("Brak danych rachunku");
        }
        List<BillReading> readings = new ArrayList<>();
        for (BillReading r : Optional.ofNullable(bill.getReadings()).orElse(List.of())) {
            readings.add(BillReading.builder()
                    .meterNumber(trimToNull(r.getMeterNumber()))
                    .zone(r.getZone() == null ? TariffZone.ALL : r.getZone())
                    .readingDate(r.getReadingDate())
                    .previousKwh(r.getPreviousKwh())
                    .currentKwh(r.getCurrentKwh())
                    .multiplier(r.getMultiplier() == null ? BigDecimal.ONE : r.getMultiplier())
                    .quantityKwh(r.getQuantityKwh())
                    .lossesKwh(r.getLossesKwh() == null ? BigDecimal.ZERO : r.getLossesKwh())
                    .method(trimToNull(r.getMethod()))
                    .build());
        }
        List<BillLine> lines = new ArrayList<>();
        int order = 0;
        for (BillLine l : Optional.ofNullable(bill.getLines()).orElse(List.of())) {
            lines.add(BillLine.builder()
                    .category(l.getCategory())
                    .name(l.getName() == null ? null : l.getName().trim().replaceAll("\\s+", " "))
                    .zone(l.getZone() == null ? TariffZone.ALL : l.getZone())
                    .lineDate(l.getLineDate())
                    .unit(l.getUnit())
                    .quantity(l.getQuantity())
                    .unitPriceNet(l.getUnitPriceNet())
                    .netAmount(l.getNetAmount())
                    .vatRate(l.getVatRate())
                    .sortOrder(order++)
                    .build());
        }
        return bill.toBuilder()
                .number(trimToNull(bill.getNumber()))
                .tariffName(trimToNull(bill.getTariffName()))
                .ppe(trimToNull(bill.getPpe()))
                .note(trimToNull(bill.getNote()))
                .fileUrl(trimToNull(bill.getFileUrl()))
                .readings(readings)
                .lines(lines)
                .build();
    }

    static void validate(Bill bill) {
        if (bill.getPeriodFrom() == null || bill.getPeriodTo() == null) {
            throw new EnergyNotValidException("Podaj okres rachunku (od - do)");
        }
        if (bill.getPeriodTo().isBefore(bill.getPeriodFrom())) {
            throw new EnergyNotValidException("Koniec okresu rachunku jest przed początkiem");
        }
        if (bill.getConsumptionKwh() == null || bill.getConsumptionKwh().signum() < 0) {
            throw new EnergyNotValidException("Podaj zużycie z rachunku (kWh)");
        }
        if (bill.getNetTotal() == null) {
            throw new EnergyNotValidException("Podaj razem netto z rachunku");
        }
        if (bill.getLines().isEmpty()) {
            throw new EnergyNotValidException("Rachunek musi mieć co najmniej jedną pozycję");
        }
        for (BillLine l : bill.getLines()) {
            String label = l.getName() == null ? "pozycja bez nazwy" : "„" + l.getName() + "”";
            if (l.getName() == null || l.getName().isEmpty() || l.getName().length() > 100) {
                throw new EnergyNotValidException("Każda pozycja musi mieć nazwę (najwyżej 100 znaków)");
            }
            if (l.getCategory() == null || l.getUnit() == null) {
                throw new EnergyNotValidException("Pozycja " + label + ": podaj kategorię (sprzedaż / dystrybucja) i jednostkę");
            }
            if (l.getQuantity() == null || l.getUnitPriceNet() == null || l.getNetAmount() == null || l.getVatRate() == null) {
                throw new EnergyNotValidException("Pozycja " + label + ": podaj ilość, cenę netto, należność i VAT");
            }
            if (l.getQuantity().signum() < 0 || l.getUnitPriceNet().isNegative()) {
                throw new EnergyNotValidException("Pozycja " + label + ": ilość i cena nie mogą być ujemne");
            }
        }
        for (BillReading r : bill.getReadings()) {
            if (r.getReadingDate() == null || r.getPreviousKwh() == null || r.getCurrentKwh() == null || r.getQuantityKwh() == null) {
                throw new EnergyNotValidException("Każdy odczyt musi mieć datę, wskazanie poprzednie, bieżące i ilość");
            }
        }
    }

    private void deleteFile(String url) {
        try {
            deleteFileUseCase.deleteFile(Module.ENERGY_BILLS, url.substring(url.lastIndexOf('/') + 1));
        } catch (RuntimeException e) {
            log.warn("Could not delete energy bill file {}", url, e);
        }
    }

    private static double round1(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private static String trimToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
