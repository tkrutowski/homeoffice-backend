package net.focik.homeoffice.energy.domain.exception;

import net.focik.homeoffice.utils.exceptions.ObjectNotFoundException;

public class MeterReadingNotFoundException extends ObjectNotFoundException {
    public MeterReadingNotFoundException(String message) {
        super(message);
    }
}
