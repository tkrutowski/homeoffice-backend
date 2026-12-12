package net.focik.homeoffice.energy.domain.service;

/**
 * Wykrywanie cyklu pracy jednego kanału z kolejnych odczytów mocy.
 * <ul>
 *   <li>Start: moc >= próg. Zdarzenie "start" dopiero po {@link #MIN_DURATION_MS} - krótkie skoki (włączenie na chwilę)
 *       nie są cyklami.</li>
 *   <li>Koniec: moc poniżej progu przez {@link #END_GRACE_MS} (pralka robi przerwy na namaczanie, zmywarka na suszenie);
 *       cykl kończy się w chwili spadku poniżej progu.</li>
 *   <li>Dłużej niż {@link #MAX_DURATION_MS} - to nie cykl, tylko urządzenie pracujące stale; porzucamy bez zapisu.</li>
 *   <li>Cykl musi zużyć co najmniej {@code minEnergyWh} - inaczej to np. krótkie doładowanie stacji odkurzacza
 *       (30 W przez minutę = 0,5 Wh); taki cykl nie ma zdarzenia startu ani końca i nie jest zapisywany.</li>
 * </ul>
 * Energia cyklu = różnica licznika {@code aenergy.total} (dokładna niezależnie od odstępu odczytów).
 */
final class CycleDetector {

    static final long MIN_DURATION_MS = 60_000;
    static final long END_GRACE_MS = 5 * 60_000;
    static final long MAX_DURATION_MS = 12 * 3_600_000L;

    sealed interface Result permits None, Started, Ended {
    }

    record None() implements Result {
    }

    record Started(long startedAt) implements Result {
    }

    record Ended(long startedAt, long endedAt, double energyWh, double peakPowerW) implements Result {
    }

    static final Result NONE = new None();

    private final double minEnergyWh;

    private Long startedAt;
    private double startTotal;
    private double peak;
    private boolean announced;
    private Long belowSince;
    private double belowTotal;

    CycleDetector() {
        this(0);
    }

    CycleDetector(double minEnergyWh) {
        this.minEnergyWh = Math.max(0, minEnergyWh);
    }

    Result update(long now, double powerW, double totalWh, int thresholdW) {
        if (startedAt == null) {
            if (powerW >= thresholdW) {
                startedAt = now;
                startTotal = totalWh;
                peak = powerW;
                announced = false;
                belowSince = null;
            }
            return NONE;
        }
        if (now - startedAt > MAX_DURATION_MS) {
            reset();
            return NONE;
        }
        if (powerW >= thresholdW) {
            belowSince = null;
            peak = Math.max(peak, powerW);
            if (!announced && now - startedAt >= MIN_DURATION_MS && totalWh - startTotal >= minEnergyWh) {
                announced = true;
                return new Started(startedAt);
            }
            return NONE;
        }
        if (belowSince == null) {
            belowSince = now;
            belowTotal = totalWh;
            return NONE;
        }
        if (now - belowSince < END_GRACE_MS) {
            return NONE;
        }
        long start = startedAt;
        long end = belowSince;
        double energy = Math.max(0, belowTotal - startTotal);
        double peakPower = peak;
        boolean real = end - start >= MIN_DURATION_MS && belowTotal - startTotal >= minEnergyWh;
        reset();
        return real ? new Ended(start, end, EnergySplitter.round(energy), peakPower) : NONE;
    }

    /** Trwający, potwierdzony cykl: [początek, energia do teraz], inaczej {@code null}. */
    double[] running(double totalWh) {
        if (startedAt == null || !announced) {
            return null;
        }
        return new double[]{startedAt, Math.max(0, totalWh - startTotal)};
    }

    private void reset() {
        startedAt = null;
        belowSince = null;
        announced = false;
        peak = 0;
    }
}
