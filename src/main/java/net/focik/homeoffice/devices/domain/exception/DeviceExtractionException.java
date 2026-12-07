package net.focik.homeoffice.devices.domain.exception;

/** Model AI niedostępny albo zwrócił coś, czego nie da się odczytać. */
public class DeviceExtractionException extends RuntimeException {
    public DeviceExtractionException(String message) {
        super(message);
    }

    public DeviceExtractionException(String message, Throwable cause) {
        super(message, cause);
    }
}
