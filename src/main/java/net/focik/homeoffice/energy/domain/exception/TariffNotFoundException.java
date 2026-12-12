package net.focik.homeoffice.energy.domain.exception;

import net.focik.homeoffice.utils.exceptions.ObjectNotFoundException;

public class TariffNotFoundException extends ObjectNotFoundException {
    public TariffNotFoundException(String message) {
        super(message);
    }
}
