package net.focik.homeoffice.energy.domain.model;

import org.javamoney.moneta.Money;

/**
 * Wyliczone ceny wersji cennika.
 *
 * @param marginalNetPerKwh   suma składników za kWh netto - koszt każdej kolejnej kWh (do kosztu urządzeń);
 *                            w taryfie strefowej (G12, G12w) - strefa dzienna / szczytowa
 * @param marginalGrossPerKwh to samo brutto
 * @param nightNetPerKwh      strefa nocna / pozaszczytowa netto; {@code null} w taryfie całodobowej
 * @param nightGrossPerKwh    to samo brutto
 * @param fixedNetPerMonth    suma opłat stałych netto za miesiąc
 * @param fixedGrossPerMonth  to samo brutto
 * @param validTo             ostatni dzień obowiązywania ({@code null} = do dziś)
 */
public record TariffSummary(Tariff tariff, java.time.LocalDate validTo, Money marginalNetPerKwh, Money marginalGrossPerKwh,
                            Money fixedNetPerMonth, Money fixedGrossPerMonth, Money nightNetPerKwh, Money nightGrossPerKwh) {

    /** Taryfa całodobowa. */
    public TariffSummary(Tariff tariff, java.time.LocalDate validTo, Money marginalNetPerKwh, Money marginalGrossPerKwh,
                         Money fixedNetPerMonth, Money fixedGrossPerMonth) {
        this(tariff, validTo, marginalNetPerKwh, marginalGrossPerKwh, fixedNetPerMonth, fixedGrossPerMonth, null, null);
    }
}
