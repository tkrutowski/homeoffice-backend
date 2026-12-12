package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.exception.RoomAlreadyExistException;
import net.focik.homeoffice.energy.domain.exception.RoomNotFoundException;
import net.focik.homeoffice.energy.domain.model.MeterChannel;
import net.focik.homeoffice.energy.domain.model.Room;
import net.focik.homeoffice.energy.domain.model.RoomOverview;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.domain.port.secondary.RoomRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("RoomService - pokoje modułu Energia")
class RoomServiceTest {

    @Mock private RoomRepository roomRepository;
    @Mock private MeterChannelRepository meterChannelRepository;
    @InjectMocks private RoomService service;

    private static Room room(Integer id, String name, Integer sort) {
        return Room.builder().id(id).name(name).sortOrder(sort).build();
    }

    @Test
    @DisplayName("nowy pokój dostaje kolejność za ostatnim i przyciętą nazwę")
    void addAppendsAtTheEnd() {
        when(roomRepository.findAll()).thenReturn(List.of(room(1, "Salon", 1), room(2, "Kuchnia", 4)));
        when(roomRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Room added = service.addRoom(Room.builder().name("  Sypialnia   dzieci ").color("#0891B2").build());

        assertThat(added.getName()).isEqualTo("Sypialnia dzieci");
        assertThat(added.getSortOrder()).isEqualTo(5);
        assertThat(added.getColor()).isEqualTo("#0891b2");
    }

    @Test
    @DisplayName("duplikat pokoju odrzucony bez względu na wielkość liter i polskie znaki")
    void rejectsDuplicate() {
        when(roomRepository.findAll()).thenReturn(List.of(room(1, "Łazienka", 1)));

        assertThatThrownBy(() -> service.addRoom(Room.builder().name("lazienka").build()))
                .isInstanceOf(RoomAlreadyExistException.class)
                .hasMessageContaining("Łazienka");
        verify(roomRepository, never()).save(any());
    }

    @Test
    @DisplayName("zmiana wielkości liter własnej nazwy jest dozwolona, kolejność zostaje")
    void renameOwnCase() {
        Room salon = room(1, "salon", 3);
        when(roomRepository.findById(1)).thenReturn(Optional.of(salon));
        when(roomRepository.findAll()).thenReturn(List.of(salon));
        when(roomRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Room updated = service.updateRoom(Room.builder().id(1).name("Salon").build());

        assertThat(updated.getName()).isEqualTo("Salon");
        assertThat(updated.getSortOrder()).isEqualTo(3);
    }

    @Test
    @DisplayName("pusta nazwa i zły kolor to błąd walidacji")
    void validation() {
        when(roomRepository.findAll()).thenReturn(List.of());
        assertThatThrownBy(() -> service.addRoom(Room.builder().name("  ").build()))
                .isInstanceOf(EnergyNotValidException.class);
        assertThatThrownBy(() -> service.addRoom(Room.builder().name("Salon").color("red").build()))
                .isInstanceOf(EnergyNotValidException.class);
    }

    @Test
    @DisplayName("lista pokoi posortowana wg kolejności, z liczbą kanałów")
    void listWithCounts() {
        when(roomRepository.findAll()).thenReturn(List.of(room(1, "Kuchnia", 2), room(2, "Salon", 1)));
        when(meterChannelRepository.findAll()).thenReturn(List.of(
                MeterChannel.builder().id(10).idRoom(1).build(),
                MeterChannel.builder().id(11).idRoom(1).build(),
                MeterChannel.builder().id(12).idRoom(null).build()));

        List<RoomOverview> rooms = service.findAllRooms();

        assertThat(rooms).extracting(r -> r.room().getName()).containsExactly("Salon", "Kuchnia");
        assertThat(rooms).extracting(RoomOverview::channelCount).containsExactly(0L, 2L);
    }

    @Test
    @DisplayName("usunięcie nieistniejącego pokoju to 404")
    void deleteMissing() {
        when(roomRepository.findById(9)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteRoom(9)).isInstanceOf(RoomNotFoundException.class);
        verify(roomRepository, never()).delete(any());
    }

    @Test
    @DisplayName("usunięcie pokoju deleguje do repozytorium (kanały zostają bez pokoju)")
    void delete() {
        when(roomRepository.findById(1)).thenReturn(Optional.of(room(1, "Salon", 1)));
        service.deleteRoom(1);
        ArgumentCaptor<Integer> id = ArgumentCaptor.forClass(Integer.class);
        verify(roomRepository).delete(id.capture());
        assertThat(id.getValue()).isEqualTo(1);
    }
}
