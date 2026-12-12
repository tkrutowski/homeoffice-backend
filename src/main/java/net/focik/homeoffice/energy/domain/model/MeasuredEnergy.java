package net.focik.homeoffice.energy.domain.model;

/** Suma pomiarów Shelly w odcinku czasu; {@code complete == false} = brakuje danych z części odcinka. */
public record MeasuredEnergy(double kwh, boolean complete) {
}
