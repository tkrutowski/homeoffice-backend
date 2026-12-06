package net.focik.homeoffice.finance.domain.loan.schedule;

/**
 * Jedno źródło harmonogramu do odczytu: plik (PDF, zdjęcie, arkusz, CSV) albo wklejony tekst.
 *
 * @param fileName  nazwa pliku (tylko do komunikatów), null dla tekstu
 * @param mediaType typ MIME pliku, "text/plain" dla tekstu
 * @param data      zawartość
 */
public record ScheduleDocument(String fileName, String mediaType, byte[] data) {
}
