package net.focik.homeoffice.energy.domain.model;

/** Czy znalezione urządzenie Shelly da się dodać jako urządzenie pomiarowe. */
public enum MeterSupport {
    /** Gen2+ bez hasła, ma co najmniej jeden kanał z pomiarem mocy. */
    SUPPORTED,
    /** Włączone uwierzytelnianie lokalne - bez hasła nie odczytamy pomiarów. */
    AUTH_REQUIRED,
    /** Gen1 ma inne API ({@code /status}, licznik w watominutach) - nieobsługiwane. */
    UNSUPPORTED_GEN1,
    /**
     * Ma pomiar mocy, ale jest niezskalibrowany (flaga {@code uncalibrated}, brak {@code apower}) - np. Plus RGBW PM.
     * Po kalibracji (aplikacja Shelly albo {@code Light.Calibrate}) kanały {@code light:N} pojawią się z pomiarem.
     */
    NEEDS_CALIBRATION,
    /** Urządzenie bez pomiaru energii (np. Presence, kamera, przekaźnik bez PM). */
    NO_METERING
}
