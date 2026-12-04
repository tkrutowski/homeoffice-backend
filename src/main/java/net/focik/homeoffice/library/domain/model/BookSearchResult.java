package net.focik.homeoffice.library.domain.model;

/**
 * Kandydat z wyszukiwania książki po tytule/autorze. To tylko skrót z listy wyników -
 * pełne dane (kategorie, opis) pobiera dopiero {@code findBookByUrl(url)}.
 *
 * @param bookId id książki z katalogu o tym samym tytule i autorze albo {@code null}, gdy jej nie ma
 */
public record BookSearchResult(
        String title,
        String authors,
        String cover,
        String url,
        String source,
        String series,
        String bookInSeriesNo,
        Integer bookId) {

    public BookSearchResult(String title, String authors, String cover, String url, String source, String series,
                            String bookInSeriesNo) {
        this(title, authors, cover, url, source, series, bookInSeriesNo, null);
    }

    public BookSearchResult withBookId(Integer id) {
        return new BookSearchResult(title, authors, cover, url, source, series, bookInSeriesNo, id);
    }
}
