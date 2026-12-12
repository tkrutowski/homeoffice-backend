package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.CloudExport;
import net.focik.homeoffice.energy.domain.model.HistoryImportResult;
import net.focik.homeoffice.energy.domain.model.Room;
import net.focik.homeoffice.energy.domain.model.RoomDailyEnergy;
import net.focik.homeoffice.energy.domain.port.secondary.CloudExportReader;
import net.focik.homeoffice.energy.domain.port.secondary.RoomDailyImportRepository;
import net.focik.homeoffice.energy.domain.port.secondary.RoomRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("EnergyHistoryImportService - import eksportu z Shelly Cloud")
class EnergyHistoryImportServiceTest {

    @Mock private CloudExportReader cloudExportReader;
    @Mock private RoomRepository roomRepository;
    @Mock private RoomDailyImportRepository roomDailyImportRepository;
    @InjectMocks private EnergyHistoryImportService service;

    private static Map<LocalDateTime, Double> series(Object... timeAndWh) {
        Map<LocalDateTime, Double> s = new TreeMap<>();
        for (int i = 0; i < timeAndWh.length; i += 2) {
            s.put(LocalDateTime.parse((String) timeAndWh[i]), (Double) timeAndWh[i + 1]);
        }
        return s;
    }

    @Test
    @DisplayName("godzinowy eksport sumowany do dni; pokoje po nazwie bez polskich znaków; nieznane zgłoszone")
    @SuppressWarnings("unchecked")
    void hourlyToDays() {
        when(cloudExportReader.read(any())).thenReturn(new CloudExport(60, Map.of(
                "LAZIENKA", series("2026-12-10T22:00", 10.0, "2026-12-10T23:00", 5.5, "2026-12-11T00:00", 4.0),
                "Garaż", series("2026-12-10T22:00", 1.0))));
        when(roomRepository.findAll()).thenReturn(List.of(Room.builder().id(3).name("Łazienka").build()));

        HistoryImportResult result = service.importCloudExport(new byte[0]);

        ArgumentCaptor<List<RoomDailyEnergy>> saved = ArgumentCaptor.forClass(List.class);
        verify(roomDailyImportRepository).saveKeepingMax(saved.capture());
        assertThat(saved.getValue()).containsExactly(
                new RoomDailyEnergy(3, LocalDate.of(2026, 12, 10), 15.5),
                new RoomDailyEnergy(3, LocalDate.of(2026, 12, 11), 4.0));
        assertThat(result.rooms()).containsExactly("Łazienka");
        assertThat(result.unknownRooms()).containsExactly("Garaż");
        assertThat(result.from()).isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(result.to()).isEqualTo(LocalDate.of(2026, 12, 11));
    }

    @Test
    @DisplayName("eksport miesięczny odrzucony z podpowiedzią, co pobrać")
    void monthlyRejected() {
        when(cloudExportReader.read(any())).thenReturn(new CloudExport(30 * 24 * 60, Map.of("Salon", series("2026-09-01T00:00", 1.0))));
        assertThatThrownBy(() -> service.importCloudExport(new byte[0]))
                .isInstanceOf(EnergyNotValidException.class).hasMessageContaining("30 dni");
        verifyNoInteractions(roomDailyImportRepository);
    }

    @Test
    @DisplayName("żaden pokój nie pasuje - błąd z nazwami z pliku")
    void noRoomMatches() {
        when(cloudExportReader.read(any())).thenReturn(new CloudExport(1440, Map.of("Salon", series("2026-11-11T00:00", 1.0))));
        when(roomRepository.findAll()).thenReturn(List.of());
        assertThatThrownBy(() -> service.importCloudExport(new byte[0]))
                .isInstanceOf(EnergyNotValidException.class).hasMessageContaining("Salon");
    }
}
