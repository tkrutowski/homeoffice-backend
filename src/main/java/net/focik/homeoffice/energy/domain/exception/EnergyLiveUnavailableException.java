package net.focik.homeoffice.energy.domain.exception;

/** Widok na żywo wyłączony na tej instancji (EC2 nie widzi sieci domowej) - 503. */
public class EnergyLiveUnavailableException extends RuntimeException {
    public EnergyLiveUnavailableException(String message) {
        super(message);
    }
}
