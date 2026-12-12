package net.focik.homeoffice.energy.domain.model;

/** Pokój z liczbą przypisanych kanałów (aktywnych i nieaktywnych). */
public record RoomOverview(Room room, long channelCount) {
}
