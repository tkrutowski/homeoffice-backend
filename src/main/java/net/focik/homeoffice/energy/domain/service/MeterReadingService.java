package net.focik.homeoffice.energy.domain.service;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.audit.AuditAction;
import net.focik.homeoffice.audit.AuditLog;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.exception.MeterReadingNotFoundException;
import net.focik.homeoffice.energy.domain.model.*;
import net.focik.homeoffice.energy.domain.model.MeterReadingRow.Source;
import net.focik.homeoffice.energy.domain.port.primary.DeleteMeterReadingUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindConsumptionUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindMeterReadingUseCase;
import net.focik.homeoffice.energy.domain.port.primary.SaveMeterReadingUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.BillRepository;
import net.focik.homeoffice.energy.domain.port.secondary.ManualReadingRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

/**
 * Odczyty głównego licznika: ręczne + z rachunków (bez kopiowania - rachunek jest jedynym źródłem swoich odczytów).
 * Pierwszy odczyt rachunku dodaje też punkt startowy: wskazanie poprzednie z dniem przed początkiem okresu.
 */
@Service
@RequiredArgsConstructor
public class MeterReadingService implements FindMeterReadingUseCase, SaveMeterReadingUseCase, DeleteMeterReadingUseCase {

    static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");

    private final ManualReadingRepository manualReadingRepository;
    private final BillRepository billRepository;
    private final FindConsumptionUseCase findConsumptionUseCase;
    private final Clock clock = Clock.system(ZONE);

    @Override
    public List<MeterReadingRow> findReadings(LocalDate from, LocalDate to) {
        return allRows().stream()
                .filter(r -> from == null || !r.readingDate().isBefore(from))
                .filter(r -> to == null || !r.readingDate().isAfter(to))
                .toList();
    }

    @Override
    public List<ReadingInterval> findIntervals(LocalDate from, LocalDate to) {
        List<MeterReadingRow> rows = allRows();
        List<ReadingInterval> intervals = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            MeterReadingRow a = rows.get(i - 1);
            MeterReadingRow b = rows.get(i);
            if ((from != null && b.readingDate().isBefore(from)) || (to != null && b.readingDate().isAfter(to))) {
                continue;
            }
            long start = moment(a);
            long end = moment(b);
            double days = (end - start) / 86_400.0;
            double usage = b.valueKwh().subtract(a.valueKwh()).doubleValue();
            MeasuredEnergy measured = findConsumptionUseCase.measuredBetween(start, end);
            boolean complete = measured.complete() && usage >= 0;
            intervals.add(new ReadingInterval(a, b, round1(days), round1(usage), days > 0 ? round1(usage / days) : 0,
                    round1(measured.kwh()),
                    complete ? round1(usage - measured.kwh()) : null,
                    complete && usage > 0 ? round1(measured.kwh() / usage * 100) : null,
                    complete));
        }
        return intervals;
    }

    @Override
    @AuditLog(action = AuditAction.CREATE, entityType = "EnergyMeterReading")
    public ManualMeterReading addReading(ManualMeterReading reading) {
        ManualMeterReading valid = validated(reading, null);
        return manualReadingRepository.save(valid);
    }

    @Override
    @AuditLog(action = AuditAction.UPDATE, entityType = "EnergyMeterReading")
    public ManualMeterReading updateReading(ManualMeterReading reading) {
        ManualMeterReading existing = get(reading == null ? null : reading.getId());
        return manualReadingRepository.save(validated(reading, existing.getId()));
    }

    @Override
    @AuditLog(action = AuditAction.DELETE, entityType = "EnergyMeterReading")
    public void deleteReading(Integer id) {
        get(id);
        manualReadingRepository.delete(id);
    }

    /** Wszystkie odczyty posortowane w czasie; odczyty rachunków bez duplikatów (ta sama data i wskazanie). */
    List<MeterReadingRow> allRows() {
        List<MeterReadingRow> rows = new ArrayList<>();
        manualReadingRepository.findAll().forEach(m -> rows.add(new MeterReadingRow(m.getId(), m.getReadingDate(),
                m.getReadingTime(), m.getValueKwh(), Source.MANUAL, null, m.getNote())));
        Set<String> billKeys = new HashSet<>();
        for (Bill bill : billRepository.findAll()) {
            List<BillReading> readings = bill.getReadings().stream()
                    .filter(r -> r.getZone() == null || r.getZone() == TariffZone.ALL)
                    .sorted(Comparator.comparing(BillReading::getReadingDate))
                    .toList();
            if (readings.isEmpty()) {
                continue;
            }
            BillReading first = readings.getFirst();
            addBillRow(rows, billKeys, bill, bill.getPeriodFrom().minusDays(1), first.getPreviousKwh(), "Początek okresu rachunku");
            readings.forEach(r -> addBillRow(rows, billKeys, bill, r.getReadingDate(), r.getCurrentKwh(), r.getMethod()));
        }
        rows.sort(Comparator.comparingLong(MeterReadingService::moment).thenComparing(MeterReadingRow::valueKwh));
        return rows;
    }

    private static void addBillRow(List<MeterReadingRow> rows, Set<String> keys, Bill bill, LocalDate date, BigDecimal value, String note) {
        if (date == null || value == null || !keys.add(date + "|" + value.stripTrailingZeros().toPlainString())) {
            return;
        }
        rows.add(new MeterReadingRow(null, date, null, value, Source.BILL, bill.getId(), note));
    }

    /** Chwila odczytu (epoch s); bez godziny = koniec dnia (północ następnego dnia). */
    static long moment(MeterReadingRow row) {
        LocalDateTime at = row.readingTime() == null ? row.readingDate().plusDays(1).atStartOfDay() : row.readingDate().atTime(row.readingTime());
        return at.atZone(ZONE).toEpochSecond();
    }

    private ManualMeterReading validated(ManualMeterReading reading, Integer id) {
        if (reading == null || reading.getReadingDate() == null || reading.getValueKwh() == null) {
            throw new EnergyNotValidException("Podaj datę i wskazanie licznika");
        }
        if (reading.getValueKwh().signum() < 0) {
            throw new EnergyNotValidException("Wskazanie licznika nie może być ujemne");
        }
        if (reading.getReadingDate().isAfter(LocalDate.now(clock))) {
            throw new EnergyNotValidException("Data odczytu jest w przyszłości");
        }
        ManualMeterReading valid = reading.toBuilder().id(id)
                .note(reading.getNote() == null || reading.getNote().isBlank() ? null : reading.getNote().trim())
                .build();
        MeterReadingRow candidate = new MeterReadingRow(id, valid.getReadingDate(), valid.getReadingTime(), valid.getValueKwh(),
                Source.MANUAL, null, null);
        long at = moment(candidate);
        for (MeterReadingRow other : allRows()) {
            if (other.source() == Source.MANUAL && Objects.equals(other.id(), id)) {
                continue;
            }
            long otherAt = moment(other);
            if (otherAt < at && other.valueKwh().compareTo(valid.getValueKwh()) > 0) {
                throw new EnergyNotValidException("Wskazanie " + plain(valid.getValueKwh()) + " jest mniejsze niż we wcześniejszym odczycie z "
                        + other.readingDate() + " (" + plain(other.valueKwh()) + ") - sprawdź liczbę");
            }
            if (otherAt > at && other.valueKwh().compareTo(valid.getValueKwh()) < 0) {
                throw new EnergyNotValidException("Wskazanie " + plain(valid.getValueKwh()) + " jest większe niż w późniejszym odczycie z "
                        + other.readingDate() + " (" + plain(other.valueKwh()) + ") - sprawdź liczbę");
            }
        }
        return valid;
    }

    private ManualMeterReading get(Integer id) {
        if (id == null) {
            throw new EnergyNotValidException("Brak id odczytu");
        }
        return manualReadingRepository.findById(id)
                .orElseThrow(() -> new MeterReadingNotFoundException("Nie ma ręcznego odczytu o id " + id));
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
