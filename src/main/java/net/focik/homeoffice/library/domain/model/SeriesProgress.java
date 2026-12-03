package net.focik.homeoffice.library.domain.model;

/**
 * Postęp użytkownika w cyklu: ile książek cyklu jest w katalogu, ile z nich przeczytał (jakiekolwiek wydanie)
 * i ile czyta teraz. Liczone po książkach, nie po pozycjach na półce.
 */
public record SeriesProgress(long bookCount, long readCount, long readNowCount) {
    public static final SeriesProgress EMPTY = new SeriesProgress(0, 0, 0);
}
