package net.focik.homeoffice.finance.domain.loan;

/**
 * Skąd pochodzi harmonogram rat: {@code CALCULATED} - równe raty wyliczone z liczby i kwoty raty,
 * {@code BANK} - wgrany harmonogram z banku (kwoty rat mogą się różnić, z rozbiciem na kapitał i odsetki).
 */
public enum ScheduleSource {
    CALCULATED, BANK
}
