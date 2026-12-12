package net.focik.homeoffice.energy.domain.model;

/** Wynik jednej kontroli rachunku. OK / WARNING (coś się nie zgadza) / INFO (informacja, np. porównanie r/r). */
public record BillCheck(Level level, String message) {
    public enum Level { OK, WARNING, INFO }
}
