package net.focik.homeoffice.energy.domain.model;

import java.util.List;

/** Rachunek odczytany z pliku (bez id) i uwagi modelu o problemach z odczytem. */
public record ParsedBill(Bill bill, List<String> notes) {
}
