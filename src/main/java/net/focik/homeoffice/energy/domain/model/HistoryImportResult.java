package net.focik.homeoffice.energy.domain.model;

import java.time.LocalDate;
import java.util.List;

/**
 * Wynik wgrania eksportu z chmury.
 *
 * @param from         pierwszy dzień w pliku
 * @param to           ostatni dzień w pliku
 * @param days         liczba zapisanych wartości pokój-dzień
 * @param rooms        pokoje dopasowane po nazwie
 * @param unknownRooms pokoje z pliku, których nie ma w module (dodaj je i wgraj plik ponownie)
 */
public record HistoryImportResult(LocalDate from, LocalDate to, int days, List<String> rooms, List<String> unknownRooms) {
}
