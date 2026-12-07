package net.focik.homeoffice.devices.domain.parse;

/**
 * Jedno źródło danych o urządzeniu: plik (zdjęcie, zrzut ekranu, PDF) albo wklejony tekst.
 *
 * @param fileName  nazwa pliku, null dla wklejonego tekstu
 * @param mediaType typ MIME, "text/plain" dla tekstu
 */
public record DeviceSourceDocument(String fileName, String mediaType, byte[] data) {
}
