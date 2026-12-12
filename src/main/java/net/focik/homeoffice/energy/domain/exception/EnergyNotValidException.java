package net.focik.homeoffice.energy.domain.exception;

import net.focik.homeoffice.utils.exceptions.ObjectNotValidException;

public class EnergyNotValidException extends ObjectNotValidException {
    public EnergyNotValidException(String message) {
        super(message);
    }
}
