package net.focik.homeoffice.library.domain.model;

/**
 * Pozycje na półce użytkownika z danej księgarni: przeczytane i jeszcze czekające (Poczekalnia + Czytam).
 * Liczone po pozycjach (wydaniach), jak dotychczasowa statystyka księgarni.
 */
public record BookstoreUsage(long readCount, long shelfCount) {
    public static final BookstoreUsage EMPTY = new BookstoreUsage(0, 0);
}
