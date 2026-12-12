package net.focik.homeoffice.energy.infrastructure.shellyexport;

import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.CloudExport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ShellyCloudExportReader - eksport CSV z panelu Shelly")
class ShellyCloudExportReaderTest {

    private final ShellyCloudExportReader reader = new ShellyCloudExportReader();

    // Skrócona kopia formatu prawdziwego eksportu (BOM, sekcje, wcięcia, "Razem zwrócono", N/A).
    private static final String DAILY = "\uFEFF" + """
            Streszczenie
            Metryczny,Wartość
            Szacowane wykorzystanie konta (kWh),300.119

            Całkowita Energia
             total_house_energy
             Czas, Wh\s
              11/11/2026 00:00 , 5376.64\s
              12/11/2026 00:00 , 10759.49\s

            Dystrybucja energii według pomieszczeń
            Pokój,Energia (kWh),Zgłoszony koszt
            Łazienka,70.495,71.97 PLN

            Pokoje na przestrzeni czasu
            Łazienka
             Zużycie
             Czas, Wh\s
              11/11/2026 00:00 , 210.5\s
              12/11/2026 00:00 , 650.25\s
              13/11/2026 00:00 , N/A\s
            \s
             Razem zwrócono
             Czas, Wh\s
              11/11/2026 00:00 , 7\s
              12/11/2026 00:00 , 0\s
            \s

            Salon
             Zużycie
             Czas, Wh\s
              11/11/2026 00:00 , 4000\s
              12/11/2026 00:00 , 4100.75\s
            \s


            Najwięksi konsumenci
            Urządzenie,Pokój,Energia (kWh),Zgłoszony koszt
            Komputer,Salon,102.742,99.63 PLN
            """;

    @Test
    @DisplayName("czyta tylko zużycie pokoi (bez 'Razem zwrócono' i N/A), krok dzienny")
    void daily() {
        CloudExport export = reader.read(DAILY.getBytes(StandardCharsets.UTF_8));

        assertThat(export.stepMinutes()).isEqualTo(24 * 60);
        assertThat(export.rooms()).containsOnlyKeys("Łazienka", "Salon");
        assertThat(export.rooms().get("Łazienka"))
                .containsEntry(LocalDateTime.parse("2026-11-11T00:00"), 210.5)
                .containsEntry(LocalDateTime.parse("2026-11-12T00:00"), 650.25)
                .hasSize(2);
        assertThat(export.rooms().get("Salon")).containsEntry(LocalDateTime.parse("2026-11-12T00:00"), 4100.75);
    }

    @Test
    @DisplayName("krok godzinowy i miesięczny rozpoznany z odstępu między punktami")
    void step() {
        String hourly = """
                Pokoje na przestrzeni czasu
                Kuchnia
                 Zużycie
                 Czas, Wh
                  10/12/2026 20:00 , 9.46
                  10/12/2026 21:00 , 5
                """;
        assertThat(reader.read(hourly.getBytes(StandardCharsets.UTF_8)).stepMinutes()).isEqualTo(60);
        String monthly = hourly.replace("10/12/2026 21:00", "10/01/2027 20:00");
        assertThat(reader.read(monthly.getBytes(StandardCharsets.UTF_8)).stepMinutes()).isGreaterThan(24 * 60);
    }

    @Test
    @DisplayName("inny plik niż eksport Shelly to czytelny błąd 400")
    void notAnExport() {
        assertThatThrownBy(() -> reader.read("Data;Kwota\n2026-01-01;12".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(EnergyNotValidException.class);
    }
}
