package net.focik.homeoffice.energy.domain.service;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.audit.AuditAction;
import net.focik.homeoffice.audit.AuditLog;
import net.focik.homeoffice.energy.domain.exception.BillNotFoundException;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.exception.TariffAlreadyExistException;
import net.focik.homeoffice.energy.domain.exception.TariffNotFoundException;
import net.focik.homeoffice.energy.domain.model.Bill;
import net.focik.homeoffice.energy.domain.model.BillLine;
import net.focik.homeoffice.energy.domain.model.BillingUnit;
import net.focik.homeoffice.energy.domain.model.Tariff;
import net.focik.homeoffice.energy.domain.model.TariffComponent;
import net.focik.homeoffice.energy.domain.model.TariffSummary;
import net.focik.homeoffice.energy.domain.model.TariffZone;
import net.focik.homeoffice.energy.domain.port.primary.DeleteTariffUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindTariffUseCase;
import net.focik.homeoffice.energy.domain.port.primary.SaveTariffUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.BillRepository;
import net.focik.homeoffice.energy.domain.port.secondary.TariffRepository;
import org.javamoney.moneta.Money;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class TariffService implements FindTariffUseCase, SaveTariffUseCase, DeleteTariffUseCase {

    static final String CURRENCY = "PLN";
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final TariffRepository tariffRepository;
    private final BillRepository billRepository;

    @Override
    public List<TariffSummary> findAllTariffs() {
        List<Tariff> all = tariffRepository.findAll();
        return all.stream()
                .sorted(Comparator.comparing((Tariff t) -> t.getName().toUpperCase())
                        .thenComparing(Tariff::getValidFrom, Comparator.reverseOrder()))
                .map(t -> summary(t, all))
                .toList();
    }

    @Override
    public TariffSummary findTariff(Integer id) {
        return summary(get(id), tariffRepository.findAll());
    }

    @Override
    public Optional<TariffSummary> findValidAt(String name, LocalDate day) {
        if (name == null || day == null) {
            return Optional.empty();
        }
        List<Tariff> all = tariffRepository.findAll();
        return all.stream()
                .filter(t -> t.getName().equalsIgnoreCase(name.trim()))
                .filter(t -> !t.getValidFrom().isAfter(day))
                .max(Comparator.comparing(Tariff::getValidFrom))
                .map(t -> summary(t, all));
    }

    @Override
    @AuditLog(action = AuditAction.CREATE, entityType = "EnergyTariff")
    public TariffSummary addTariff(Tariff tariff) {
        Tariff valid = validated(tariff, null);
        return summary(tariffRepository.save(valid), tariffRepository.findAll());
    }

    @Override
    @AuditLog(action = AuditAction.UPDATE, entityType = "EnergyTariff")
    public TariffSummary updateTariff(Tariff tariff) {
        Tariff existing = get(tariff == null ? null : tariff.getId());
        Tariff valid = validated(tariff, existing.getId());
        return summary(tariffRepository.save(valid), tariffRepository.findAll());
    }

    @Override
    @AuditLog(action = AuditAction.CREATE, entityType = "EnergyTariff")
    public TariffSummary createFromBill(Integer idBill, LocalDate validFrom) {
        Bill bill = billRepository.findById(idBill)
                .orElseThrow(() -> new BillNotFoundException("Nie ma rachunku o id " + idBill));
        // Ostatni podokres rachunku: ceny z pozycji z najpóźniejszą datą (pozycje bez daty traktujemy jak najnowsze).
        Map<String, BillLine> latest = new LinkedHashMap<>();
        for (BillLine line : bill.getLines()) {
            String key = line.getCategory() + "|" + RoomService.normalize(line.getName()) + "|" + line.getUnit() + "|" + line.getZone();
            BillLine current = latest.get(key);
            if (current == null || isLater(line.getLineDate(), current.getLineDate())) {
                latest.put(key, line);
            }
        }
        List<TariffComponent> components = new ArrayList<>();
        int order = 0;
        for (BillLine line : latest.values()) {
            components.add(TariffComponent.builder()
                    .name(line.getName())
                    .category(line.getCategory())
                    .billing(line.getUnit())
                    .zone(line.getZone() == null ? TariffZone.ALL : line.getZone())
                    .netPrice(line.getUnitPriceNet())
                    .vatRate(line.getVatRate())
                    .sortOrder(order++)
                    .build());
        }
        Tariff tariff = Tariff.builder()
                .name(bill.getTariffName() == null || bill.getTariffName().isBlank() ? "G11" : bill.getTariffName().trim())
                .validFrom(validFrom != null ? validFrom : defaultValidFrom(bill))
                .note("Utworzony z rachunku za okres " + bill.getPeriodFrom() + " – " + bill.getPeriodTo())
                .components(components)
                .build();
        return addTariff(tariff);
    }

    @Override
    @AuditLog(action = AuditAction.DELETE, entityType = "EnergyTariff")
    public void deleteTariff(Integer id) {
        get(id);
        tariffRepository.delete(id);
    }

    /** Dzień po przedostatniej dacie podokresu (początek ostatniego podokresu), inaczej początek okresu rachunku. */
    static LocalDate defaultValidFrom(Bill bill) {
        List<LocalDate> dates = bill.getLines().stream().map(BillLine::getLineDate).filter(Objects::nonNull)
                .distinct().sorted().toList();
        if (dates.size() >= 2) {
            return dates.get(dates.size() - 2).plusDays(1);
        }
        return bill.getPeriodFrom();
    }

    private static boolean isLater(LocalDate candidate, LocalDate current) {
        if (candidate == null) {
            return true;
        }
        return current != null && candidate.isAfter(current);
    }

    private Tariff get(Integer id) {
        if (id == null) {
            throw new EnergyNotValidException("Brak id cennika");
        }
        return tariffRepository.findById(id).orElseThrow(() -> new TariffNotFoundException("Nie ma cennika o id " + id));
    }

    private Tariff validated(Tariff tariff, Integer id) {
        if (tariff == null) {
            throw new EnergyNotValidException("Brak danych cennika");
        }
        String name = tariff.getName() == null ? "" : tariff.getName().trim();
        if (name.isEmpty() || name.length() > 20) {
            throw new EnergyNotValidException("Podaj nazwę taryfy (np. G11), najwyżej 20 znaków");
        }
        if (tariff.getValidFrom() == null) {
            throw new EnergyNotValidException("Podaj datę, od której obowiązuje cennik");
        }
        tariffRepository.findAll().stream()
                .filter(t -> !Objects.equals(t.getId(), id))
                .filter(t -> t.getName().equalsIgnoreCase(name) && t.getValidFrom().equals(tariff.getValidFrom()))
                .findFirst()
                .ifPresent(t -> {
                    throw new TariffAlreadyExistException("Cennik " + name + " od " + t.getValidFrom() + " już jest");
                });
        if (tariff.getComponents() == null || tariff.getComponents().isEmpty()) {
            throw new EnergyNotValidException("Cennik musi mieć co najmniej jeden składnik");
        }
        List<TariffComponent> components = new ArrayList<>();
        int order = 0;
        for (TariffComponent c : tariff.getComponents()) {
            String cname = c.getName() == null ? "" : c.getName().trim().replaceAll("\\s+", " ");
            if (cname.isEmpty() || cname.length() > 100) {
                throw new EnergyNotValidException("Każdy składnik cennika musi mieć nazwę (najwyżej 100 znaków)");
            }
            if (c.getCategory() == null || c.getBilling() == null) {
                throw new EnergyNotValidException("Składnik „" + cname + "”: podaj kategorię i sposób rozliczenia");
            }
            if (c.getNetPrice() == null || c.getNetPrice().isNegative()) {
                throw new EnergyNotValidException("Składnik „" + cname + "”: cena netto nie może być ujemna");
            }
            if (c.getVatRate() == null || c.getVatRate().signum() < 0 || c.getVatRate().compareTo(HUNDRED) > 0) {
                throw new EnergyNotValidException("Składnik „" + cname + "”: stawka VAT od 0 do 100%");
            }
            components.add(c.toBuilder().id(null).name(cname).zone(c.getZone() == null ? TariffZone.ALL : c.getZone())
                    .sortOrder(c.getSortOrder() == null ? order : c.getSortOrder()).build());
            order++;
        }
        return Tariff.builder().id(id).name(name).validFrom(tariff.getValidFrom()).note(trimToNull(tariff.getNote()))
                .components(components).build();
    }

    static TariffSummary summary(Tariff tariff, List<Tariff> all) {
        LocalDate validTo = all.stream()
                .filter(t -> t.getName().equalsIgnoreCase(tariff.getName()) && t.getValidFrom().isAfter(tariff.getValidFrom()))
                .map(Tariff::getValidFrom)
                .min(Comparator.naturalOrder())
                .map(d -> d.minusDays(1))
                .orElse(null);
        boolean zoned = tariff.getComponents().stream().anyMatch(c -> c.getZone() != null && c.getZone() != TariffZone.ALL);
        BigDecimal[] day = kwhPrice(tariff, zoned ? TariffZone.DAY : TariffZone.ALL);
        BigDecimal monthNet = BigDecimal.ZERO;
        BigDecimal monthGross = BigDecimal.ZERO;
        for (TariffComponent c : tariff.getComponents()) {
            if (c.getBilling() == BillingUnit.PER_MONTH) {
                monthNet = monthNet.add(c.getNetPrice().getNumberStripped());
                monthGross = monthGross.add(gross(c));
            }
        }
        BigDecimal[] night = zoned ? kwhPrice(tariff, TariffZone.NIGHT) : null;
        return new TariffSummary(tariff, validTo, money(day[0], 4), money(day[1], 4), money(monthNet, 2), money(monthGross, 2),
                night == null ? null : money(night[0], 4), night == null ? null : money(night[1], 4));
    }

    /** [netto, brutto] za kWh w strefie: składniki całodobowe + składniki tej strefy. */
    static BigDecimal[] kwhPrice(Tariff tariff, TariffZone zone) {
        BigDecimal net = BigDecimal.ZERO;
        BigDecimal gross = BigDecimal.ZERO;
        for (TariffComponent c : tariff.getComponents()) {
            TariffZone z = c.getZone() == null ? TariffZone.ALL : c.getZone();
            if (c.getBilling() == BillingUnit.PER_KWH && (z == TariffZone.ALL || z == zone)) {
                net = net.add(c.getNetPrice().getNumberStripped());
                gross = gross.add(gross(c));
            }
        }
        return new BigDecimal[]{net, gross};
    }

    private static BigDecimal gross(TariffComponent c) {
        return c.getNetPrice().getNumberStripped().multiply(HUNDRED.add(c.getVatRate())).divide(HUNDRED, 6, RoundingMode.HALF_UP);
    }

    private static Money money(BigDecimal value, int scale) {
        return Money.of(value.setScale(scale, RoundingMode.HALF_UP), CURRENCY);
    }

    private static String trimToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
