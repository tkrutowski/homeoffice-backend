package net.focik.homeoffice.energy.domain.exception;

import net.focik.homeoffice.utils.exceptions.ObjectNotFoundException;

public class MeterChannelNotFoundException extends ObjectNotFoundException {
    public MeterChannelNotFoundException(String message) {
        super(message);
    }
}
