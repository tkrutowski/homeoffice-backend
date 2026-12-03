package net.focik.homeoffice.library.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Tom cyklu znaleziony w źródle (strona cyklu w lubimyczytac / legimi / upolujebooka), którego nie ma w katalogu.
 * {@code dismissed} = użytkownik go ukrył (np. inne wydanie) - nie liczy się do znacznika „nowe”
 * i nie wraca przy kolejnym sprawdzeniu.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class SeriesNewVolume {
    private Long id;
    private Integer seriesId;
    /** Host źródła, np. lubimyczytac.pl. */
    private String source;
    /** Adres strony książki - do importu (GET /book/url). */
    private String url;
    private String title;
    private String bookInSeriesNo;
    private String cover;
    private String authors;
    private LocalDateTime foundAt;
    private boolean dismissed;
}
