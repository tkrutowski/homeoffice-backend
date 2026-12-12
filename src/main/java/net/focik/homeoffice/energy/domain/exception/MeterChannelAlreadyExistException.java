package net.focik.homeoffice.energy.domain.exception;

import net.focik.homeoffice.utils.exceptions.ObjectAlreadyExistException;

public class MeterChannelAlreadyExistException extends ObjectAlreadyExistException {
    public MeterChannelAlreadyExistException(String message) {
        super(message);
    }
}
