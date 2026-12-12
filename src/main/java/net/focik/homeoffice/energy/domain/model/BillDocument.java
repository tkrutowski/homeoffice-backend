package net.focik.homeoffice.energy.domain.model;

/** Plik rachunku do odczytu (PDF albo zdjęcie). */
public record BillDocument(byte[] data, String mediaType, String fileName) {
}
