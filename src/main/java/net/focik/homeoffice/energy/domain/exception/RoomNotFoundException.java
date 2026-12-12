package net.focik.homeoffice.energy.domain.exception;

import net.focik.homeoffice.utils.exceptions.ObjectNotFoundException;

public class RoomNotFoundException extends ObjectNotFoundException {
    public RoomNotFoundException(String message) {
        super(message);
    }
}
