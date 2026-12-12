package net.focik.homeoffice.energy.domain.model;

/** Okres sumowania historii zużycia (w czasie polskim). */
public enum Granularity {
    HOUR(31), DAY(400), MONTH(3_660);

    /** Najdłuższy zakres (dni) dla tego podziału - żeby jedno zapytanie nie czytało całej tabeli godzinowej. */
    private final int maxDays;

    Granularity(int maxDays) {
        this.maxDays = maxDays;
    }

    public int maxDays() {
        return maxDays;
    }
}
