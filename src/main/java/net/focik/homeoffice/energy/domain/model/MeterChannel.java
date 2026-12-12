package net.focik.homeoffice.energy.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Kanał pomiarowy urządzenia Shelly - to, co użytkownik widzi jako "urządzenie" (Zmywarka, Lodówka).
 * Urządzenie z jednym pomiarem ma jeden kanał ({@code switch:0} albo {@code pm1:0}), np. 2PM Gen3 ma dwa.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class MeterChannel {
    private Integer id;
    private PowerMeter powerMeter;
    /** Komponent w RPC Shelly, np. {@code switch:0}, {@code pm1:0}. Niezmienny po dodaniu. */
    private String component;
    private String name;
    /** {@code null} = bez pokoju. */
    private Integer idRoom;
    /** Opcjonalne powiązanie z urządzeniem z modułu Urządzenia. */
    private Integer idDevice;
    private boolean active;
    /** Moc (W), powyżej której urządzenie "pracuje" - do wykrywania cykli i stanu na żywo. */
    private Integer workingThresholdW;
    /** Wykrywać cykle pracy (pralka, zmywarka); dla urządzeń pracujących stale albo cyklicznie (lodówka) - nie. */
    private boolean trackCycles;
    /** Ostatni odczyt licznika {@code aenergy.total} (Wh) - punkt odniesienia dla kolektora; zarządza nim tylko kolektor. */
    private Double lastEnergyTotalWh;
    /** Czas ostatniego odczytu licznika, epoch UTC w sekundach. */
    private Long lastReadingEpoch;
}
