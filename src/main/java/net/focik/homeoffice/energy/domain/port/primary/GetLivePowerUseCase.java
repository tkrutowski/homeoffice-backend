package net.focik.homeoffice.energy.domain.port.primary;

import net.focik.homeoffice.energy.domain.model.LiveView;

public interface GetLivePowerUseCase {
    /**
     * Stan na żywo i nowe próbki/zdarzenia po kursorze {@code after} ({@code null} = pierwsze zapytanie).
     * Każde wywołanie przyspiesza odczyty do 2 s na minutę. Wyłączony na instancji = {@code EnergyLiveUnavailableException}.
     */
    LiveView getLive(Long after);
}
