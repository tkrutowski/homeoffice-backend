package net.focik.homeoffice.energy.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Wersja cennika (np. G11 od 30.09.2026). Obowiązuje od {@link #validFrom} do dnia przed następną wersją tej samej
 * taryfy - zmiana ceny to nowa wersja, więc stare rachunki sprawdzamy po starych cenach.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class Tariff {
    private Integer id;
    /** G11, G12, G12w... */
    private String name;
    private LocalDate validFrom;
    private String note;
    @Builder.Default
    private List<TariffComponent> components = new ArrayList<>();
}
