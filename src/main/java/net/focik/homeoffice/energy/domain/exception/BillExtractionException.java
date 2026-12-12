package net.focik.homeoffice.energy.domain.exception;

/** Odczyt rachunku przez Claude niedostępny albo się nie udał - 503. */
public class BillExtractionException extends RuntimeException {
    public BillExtractionException(String message) {
        super(message);
    }

    public BillExtractionException(String message, Throwable cause) {
        super(message, cause);
    }
}
