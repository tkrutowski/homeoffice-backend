package net.focik.homeoffice.energy.domain.model;

import java.util.List;
import java.util.Map;

/**
 * Stan "na żywo" dla {@code GET /energy/live}. Czasy w milisekundach epoch (UTC).
 *
 * @param cursor     numer ostatniej próbki/zdarzenia - klient odsyła go jako {@code after}
 * @param gap        brakuje próbek między {@code after} a obecnym buforem (restart aplikacji albo za stary kursor)
 * @param intervalMs obecny odstęp odczytów (2 s, gdy ktoś ogląda; 10 s w tle)
 * @param samples    nowe próbki mocy (pierwsze zapytanie: całe okno, do 60 min)
 * @param events     nowe zdarzenia (pierwsze zapytanie: ostatnie 20)
 */
public record LiveView(String source, long generatedAt, long cursor, boolean gap, long intervalMs,
                       House house, List<RoomPower> rooms, List<ChannelLive> channels,
                       List<Sample> samples, List<LiveEvent> events) {

    /** @param todayCostPln koszt wg ceny krańcowej brutto z konfiguracji (prawdziwy cennik w etapie 4) */
    public record House(double powerW, double todayWh, double todayCostPln) {
    }

    /** @param idRoom {@code null} = bez pokoju */
    public record RoomPower(Integer idRoom, double powerW) {
    }

    public enum State { WORKING, STANDBY, OFF, OFFLINE }

    /**
     * @param lastSeenAt ostatni udany odczyt
     * @param cycle      trwający cykl (tylko kanały ze śledzeniem cykli), inaczej {@code null}
     */
    public record ChannelLive(Integer id, String name, Integer idRoom, State state, Double powerW, Double voltage,
                              Double current, double todayWh, Long lastSeenAt, RunningCycle cycle) {
    }

    public record RunningCycle(long startedAt, double energyWh, double costPln) {
    }

    /** @param powerW moc kanałów w W wg id kanału (offline - brak wpisu) */
    public record Sample(long seq, long at, Map<Integer, Double> powerW) {
    }

    public enum EventType { CYCLE_START, CYCLE_END, HIGH_POWER, OFFLINE, ONLINE }

    public record LiveEvent(long seq, long at, EventType type, Integer idMeterChannel, String message) {
    }
}
