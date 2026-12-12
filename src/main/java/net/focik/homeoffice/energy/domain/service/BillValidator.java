package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.model.Bill;
import net.focik.homeoffice.energy.domain.model.BillCheck;
import net.focik.homeoffice.energy.domain.model.BillCheck.Level;
import net.focik.homeoffice.energy.domain.model.BillLine;
import net.focik.homeoffice.energy.domain.model.BillReading;
import net.focik.homeoffice.energy.domain.model.BillingUnit;
import net.focik.homeoffice.energy.domain.model.Tariff;
import net.focik.homeoffice.energy.domain.model.TariffComponent;
import net.focik.homeoffice.energy.domain.model.TariffZone;
import org.javamoney.moneta.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Kontrola rachunku: ilość × cena, odczyty licznika, sumy, VAT, ceny vs cennik obowiązujący w dniu pozycji.
 * Nic nie blokuje zapisu - wynik to lista uwag dla użytkownika.
 */
final class BillValidator {

    private static final BigDecimal AMOUNT_TOLERANCE = new BigDecimal("0.01");
    private static final BigDecimal TOTAL_TOLERANCE = new BigDecimal("0.02");
    private static final BigDecimal KWH_TOLERANCE = new BigDecimal("0.001");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private BillValidator() {
    }

    /** @param tariffAt cennik (taryfy z rachunku) obowiązujący w danym dniu */
    static List<BillCheck> check(Bill bill, Function<LocalDate, Optional<Tariff>> tariffAt) {
        List<BillCheck> checks = new ArrayList<>();
        checkLineAmounts(bill, checks);
        checkReadings(bill, checks);
        checkKwhLines(bill, checks);
        checkTotals(bill, checks);
        checkPrices(bill, tariffAt, checks);
        if (bill.getPriorPeriodKwh() != null && bill.getPriorPeriodKwh().signum() > 0 && bill.getConsumptionKwh() != null) {
            BigDecimal change = bill.getConsumptionKwh().subtract(bill.getPriorPeriodKwh())
                    .multiply(BigDecimal.valueOf(100)).divide(bill.getPriorPeriodKwh(), 0, RoundingMode.HALF_UP);
            checks.add(new BillCheck(Level.INFO, "Rok temu w tym okresie " + kwh(bill.getPriorPeriodKwh()) + " kWh ("
                    + (change.signum() > 0 ? "+" : "") + change + "%)"));
        }
        return checks;
    }

    private static void checkLineAmounts(Bill bill, List<BillCheck> checks) {
        int ok = 0;
        for (BillLine line : bill.getLines()) {
            BigDecimal expected = line.getQuantity().multiply(amount(line.getUnitPriceNet())).setScale(2, RoundingMode.HALF_UP);
            BigDecimal actual = amount(line.getNetAmount());
            if (expected.subtract(actual).abs().compareTo(AMOUNT_TOLERANCE) > 0) {
                checks.add(new BillCheck(Level.WARNING, String.format("%s%s: %s × %s = %s zł, na rachunku %s zł",
                        line.getName(), dateSuffix(line.getLineDate()), kwh(line.getQuantity()), price(line.getUnitPriceNet()),
                        money(expected), money(actual))));
            } else {
                ok++;
            }
        }
        if (ok > 0) {
            checks.add(new BillCheck(Level.OK, "Ilość × cena zgadza się w " + ok + " " + positions(ok)));
        }
    }

    private static void checkReadings(Bill bill, List<BillCheck> checks) {
        if (bill.getReadings().isEmpty()) {
            return;
        }
        BigDecimal sum = BigDecimal.ZERO;
        boolean allOk = true;
        for (BillReading r : bill.getReadings()) {
            BigDecimal multiplier = r.getMultiplier() == null ? BigDecimal.ONE : r.getMultiplier();
            BigDecimal expected = r.getCurrentKwh().subtract(r.getPreviousKwh()).multiply(multiplier);
            if (expected.subtract(r.getQuantityKwh()).abs().compareTo(KWH_TOLERANCE) > 0) {
                allOk = false;
                checks.add(new BillCheck(Level.WARNING, String.format("Odczyt %s: %s − %s = %s kWh, na rachunku %s kWh",
                        r.getReadingDate().format(DATE), kwh(r.getCurrentKwh()), kwh(r.getPreviousKwh()), kwh(expected), kwh(r.getQuantityKwh()))));
            }
            sum = sum.add(r.getQuantityKwh()).add(r.getLossesKwh() == null ? BigDecimal.ZERO : r.getLossesKwh());
        }
        if (bill.getConsumptionKwh() != null && sum.subtract(bill.getConsumptionKwh()).abs().compareTo(KWH_TOLERANCE) > 0) {
            checks.add(new BillCheck(Level.WARNING, "Suma odczytów " + kwh(sum) + " kWh, a zużycie na rachunku " + kwh(bill.getConsumptionKwh()) + " kWh"));
        } else if (allOk) {
            checks.add(new BillCheck(Level.OK, "Różnice wskazań licznika = zużycie " + kwh(sum) + " kWh"));
        }
    }

    /** Każda opłata za kWh (sprzedaż i dystrybucja) powinna obejmować całe zużycie. */
    private static void checkKwhLines(Bill bill, List<BillCheck> checks) {
        if (bill.getConsumptionKwh() == null) {
            return;
        }
        bill.getLines().stream()
                .filter(l -> l.getUnit() == BillingUnit.PER_KWH)
                .map(l -> l.getCategory() + "|" + RoomService.normalize(l.getName()) + "|" + l.getZone())
                .distinct()
                .forEach(key -> {
                    List<BillLine> group = bill.getLines().stream()
                            .filter(l -> l.getUnit() == BillingUnit.PER_KWH
                                    && key.equals(l.getCategory() + "|" + RoomService.normalize(l.getName()) + "|" + l.getZone()))
                            .toList();
                    BigDecimal sum = group.stream().map(BillLine::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
                    if (sum.subtract(bill.getConsumptionKwh()).abs().compareTo(KWH_TOLERANCE) > 0) {
                        checks.add(new BillCheck(Level.WARNING, group.getFirst().getName() + ": naliczono za " + kwh(sum)
                                + " kWh, a zużycie to " + kwh(bill.getConsumptionKwh()) + " kWh"));
                    }
                });
    }

    private static void checkTotals(Bill bill, List<BillCheck> checks) {
        BigDecimal lines = bill.getLines().stream().map(l -> amount(l.getNetAmount())).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal net = amount(bill.getNetTotal());
        if (lines.subtract(net).abs().compareTo(TOTAL_TOLERANCE) > 0) {
            checks.add(new BillCheck(Level.WARNING, "Suma pozycji " + money(lines) + " zł, a razem netto na rachunku " + money(net) + " zł"));
        } else {
            checks.add(new BillCheck(Level.OK, "Suma pozycji = " + money(net) + " zł netto"));
        }
        if (bill.getVatTotal() != null) {
            BigDecimal expectedVat = bill.getLines().stream()
                    .map(l -> amount(l.getNetAmount()).multiply(l.getVatRate()).divide(BigDecimal.valueOf(100)))
                    .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
            if (expectedVat.subtract(amount(bill.getVatTotal())).abs().compareTo(TOTAL_TOLERANCE) > 0) {
                checks.add(new BillCheck(Level.WARNING, "VAT powinien wynosić " + money(expectedVat) + " zł, na rachunku "
                        + money(amount(bill.getVatTotal())) + " zł"));
            }
        }
        if (bill.getVatTotal() != null && bill.getGrossTotal() != null
                && net.add(amount(bill.getVatTotal())).subtract(amount(bill.getGrossTotal())).abs().compareTo(TOTAL_TOLERANCE) > 0) {
            checks.add(new BillCheck(Level.WARNING, "Netto + VAT ≠ brutto na rachunku (" + money(amount(bill.getGrossTotal())) + " zł)"));
        }
    }

    private static void checkPrices(Bill bill, Function<LocalDate, Optional<Tariff>> tariffAt, List<BillCheck> checks) {
        int ok = 0;
        boolean anyTariff = false;
        List<String> missing = new ArrayList<>();
        for (BillLine line : bill.getLines()) {
            LocalDate day = line.getLineDate() != null ? line.getLineDate() : bill.getPeriodTo();
            Optional<Tariff> tariff = day == null ? Optional.empty() : tariffAt.apply(day);
            if (tariff.isEmpty()) {
                continue;
            }
            anyTariff = true;
            Optional<TariffComponent> component = tariff.get().getComponents().stream()
                    .filter(c -> RoomService.normalize(c.getName()).equals(RoomService.normalize(line.getName())))
                    .filter(c -> c.getBilling() == line.getUnit() && zone(c.getZone()) == zone(line.getZone()))
                    .findFirst();
            if (component.isEmpty()) {
                if (!missing.contains(line.getName())) {
                    missing.add(line.getName());
                }
                continue;
            }
            if (amount(component.get().getNetPrice()).compareTo(amount(line.getUnitPriceNet())) != 0) {
                checks.add(new BillCheck(Level.WARNING, String.format("%s%s: cena %s zł, a w cenniku %s od %s: %s zł",
                        line.getName(), dateSuffix(line.getLineDate()), price(line.getUnitPriceNet()), tariff.get().getName(),
                        tariff.get().getValidFrom().format(DATE), price(component.get().getNetPrice()))));
            } else {
                ok++;
            }
        }
        if (!anyTariff) {
            checks.add(new BillCheck(Level.INFO, "Brak cennika na okres rachunku - możesz go utworzyć z tego rachunku"));
            return;
        }
        if (ok > 0) {
            checks.add(new BillCheck(Level.OK, "Ceny zgodne z cennikiem w " + ok + " " + positions(ok)));
        }
        if (!missing.isEmpty()) {
            checks.add(new BillCheck(Level.INFO, "Pozycji nie ma w cenniku: " + String.join(", ", missing)));
        }
    }

    private static TariffZone zone(TariffZone zone) {
        return zone == null ? TariffZone.ALL : zone;
    }

    static BigDecimal amount(Money money) {
        return money == null ? BigDecimal.ZERO : money.getNumberStripped();
    }

    private static String dateSuffix(LocalDate date) {
        return date == null ? "" : " (" + date.format(DATE) + ")";
    }

    /** Miejscownik: „w 1 pozycji”, „w 14 pozycjach”. */
    private static String positions(int n) {
        return n == 1 ? "pozycji" : "pozycjach";
    }

    private static final DecimalFormatSymbols PL = DecimalFormatSymbols.getInstance(Locale.forLanguageTag("pl-PL"));

    private static String money(BigDecimal value) {
        return new DecimalFormat("#,##0.00", PL).format(value);
    }

    private static String price(Money value) {
        return new DecimalFormat("0.0000", PL).format(amount(value));
    }

    private static String kwh(BigDecimal value) {
        return new DecimalFormat("#,##0.###", PL).format(Objects.requireNonNullElse(value, BigDecimal.ZERO));
    }

}
