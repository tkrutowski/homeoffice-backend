package net.focik.homeoffice.energy.domain.exception;

import net.focik.homeoffice.utils.exceptions.ObjectAlreadyExistException;

public class BillAlreadyExistException extends ObjectAlreadyExistException {
    public BillAlreadyExistException(String message) {
        super(message);
    }
}
