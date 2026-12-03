package net.focik.homeoffice.library.domain.model;

/**
 * Postęp użytkownika w książkach autora: ile jego książek jest w katalogu, ile z nich przeczytał
 * (jakiekolwiek wydanie) i ile czyta teraz. Liczone po książkach, nie po pozycjach na półce.
 */
public record AuthorProgress(long bookCount, long readCount, long readNowCount) {
    public static final AuthorProgress EMPTY = new AuthorProgress(0, 0, 0);
}
