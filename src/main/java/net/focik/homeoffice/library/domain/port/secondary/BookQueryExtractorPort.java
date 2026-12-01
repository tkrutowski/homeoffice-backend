package net.focik.homeoffice.library.domain.port.secondary;

import net.focik.homeoffice.library.domain.exception.BookQueryExtractionException;
import net.focik.homeoffice.library.domain.model.BookQuery;

/**
 * Rozumie wolny tekst ("znajdź mi książkę X autora Y") albo zdjęcie okładki i wyciąga z nich tytuł,
 * autora i podpowiedzi.
 */
public interface BookQueryExtractorPort {

    /**
     * @param text niepusty tekst użytkownika
     * @return zapytanie; pola, których w tekście nie ma, są {@code null}
     * @throws BookQueryExtractionException gdy tekstu nie udało się zinterpretować
     */
    BookQuery extract(String text);

    /**
     * Odczytuje tytuł i autora ze zdjęcia okładki (albo strony tytułowej) jednej książki.
     * Wynik ma zawsze intencję {@code FIND_BOOK}; gdy na zdjęciu nie ma czytelnego tytułu, {@code title} jest {@code null}.
     *
     * @param image    bajty obrazu
     * @param mimeType typ obrazu: {@code image/jpeg}, {@code image/png}, {@code image/gif} albo {@code image/webp}
     * @throws BookQueryExtractionException gdy obrazu nie udało się przeanalizować
     */
    BookQuery extractFromImage(byte[] image, String mimeType);
}
