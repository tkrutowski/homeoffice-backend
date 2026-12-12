package net.focik.homeoffice.energy.domain.exception;

import net.focik.homeoffice.utils.exceptions.ObjectAlreadyExistException;

public class TariffAlreadyExistException extends ObjectAlreadyExistException {
    public TariffAlreadyExistException(String message) {
        super(message);
    }
}
