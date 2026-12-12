package net.focik.homeoffice.energy.domain.exception;

import net.focik.homeoffice.utils.exceptions.ObjectNotFoundException;

public class BillNotFoundException extends ObjectNotFoundException {
    public BillNotFoundException(String message) {
        super(message);
    }
}
