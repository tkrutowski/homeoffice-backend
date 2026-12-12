package net.focik.homeoffice.energy.domain.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.Set;

/** Dni ustawowo wolne od pracy w Polsce (strefa pozaszczytowa G12w obejmuje je w całości). */
final class PolishHolidays {

    private static final Set<MonthDay> FIXED = Set.of(
            MonthDay.of(1, 1), MonthDay.of(1, 6), MonthDay.of(5, 1), MonthDay.of(5, 3), MonthDay.of(8, 15),
            MonthDay.of(11, 1), MonthDay.of(11, 11), MonthDay.of(12, 25), MonthDay.of(12, 26));

    private PolishHolidays() {
    }

    static boolean isHoliday(LocalDate date) {
        if (FIXED.contains(MonthDay.from(date))) {
            return true;
        }
        // Wigilia jest dniem wolnym od 2025 r.
        if (date.getYear() >= 2025 && date.getMonthValue() == 12 && date.getDayOfMonth() == 24) {
            return true;
        }
        LocalDate easter = easterSunday(date.getYear());
        // Wielkanoc i Zielone Świątki wypadają w niedzielę; liczą się poniedziałek wielkanocny i Boże Ciało.
        return date.equals(easter) || date.equals(easter.plusDays(1)) || date.equals(easter.plusDays(49)) || date.equals(easter.plusDays(60));
    }

    static boolean isWeekendOrHoliday(LocalDate date) {
        return date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY || isHoliday(date);
    }

    /** Algorytm Meeusa/Jonesa/Butchera (kalendarz gregoriański). */
    static LocalDate easterSunday(int year) {
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31;
        int day = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(year, month, day);
    }
}
