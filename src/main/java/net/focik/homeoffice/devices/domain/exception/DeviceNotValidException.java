package net.focik.homeoffice.devices.domain.exception;

import net.focik.homeoffice.utils.exceptions.ObjectNotValidException;

public class DeviceNotValidException extends ObjectNotValidException {
    public DeviceNotValidException(String message) {
        super(message);
    }
}
