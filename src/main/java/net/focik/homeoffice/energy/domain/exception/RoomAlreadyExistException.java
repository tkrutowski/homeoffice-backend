package net.focik.homeoffice.energy.domain.exception;

import net.focik.homeoffice.utils.exceptions.ObjectAlreadyExistException;

public class RoomAlreadyExistException extends ObjectAlreadyExistException {
    public RoomAlreadyExistException(String message) {
        super(message);
    }
}
