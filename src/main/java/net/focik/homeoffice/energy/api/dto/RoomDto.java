package net.focik.homeoffice.energy.api.dto;

/** @param channelCount liczba kanałów w pokoju - tylko w {@code GET /room}, przy zapisie ignorowane */
public record RoomDto(Integer id, String name, String color, Integer sortOrder, Long channelCount) {
}
