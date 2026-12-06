package net.focik.homeoffice.finance.domain.exception;

/** Odczyt harmonogramu przez model AI się nie udał (brak klucza, błąd lub przeciążenie API) - HTTP 503. */
public class LoanScheduleExtractionException extends RuntimeException {
    public LoanScheduleExtractionException(String message) {
        super(message);
    }

    public LoanScheduleExtractionException(String message, Throwable cause) {
        super(message, cause);
    }
}
