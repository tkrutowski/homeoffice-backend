package net.focik.homeoffice.library.domain;

import net.focik.homeoffice.library.domain.model.ReadingStatus;
import net.focik.homeoffice.library.domain.port.secondary.UserBookRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserBookService - status książki na półce")
class UserBookServiceShelfStatusTest {

    @Mock
    private UserBookRepository userBookRepository;

    @InjectMocks
    private UserBookService service;

    @Test
    @DisplayName("z kilku pozycji wybiera najważniejszy status: Czytam > Poczekalnia > Przeczytana")
    void picksMostRelevantStatus() {
        when(userBookRepository.findReadingStatusesByUserAndBooks(7L, List.of(1, 2, 3, 4))).thenReturn(Map.of(
                1, List.of(ReadingStatus.READ, ReadingStatus.READ_NOW),
                2, List.of(ReadingStatus.READ, ReadingStatus.NOT_READ),
                3, List.of(ReadingStatus.READ, ReadingStatus.READ)));

        Map<Integer, ReadingStatus> result = service.findShelfStatuses(7L, List.of(1, 2, 3, 4));

        assertThat(result).containsExactlyInAnyOrderEntriesOf(Map.of(
                1, ReadingStatus.READ_NOW,
                2, ReadingStatus.NOT_READ,
                3, ReadingStatus.READ));
        assertThat(result).doesNotContainKey(4);
    }

    @Test
    @DisplayName("pusta lista książek nie odpytuje bazy")
    void emptyIdsSkipQuery() {
        assertThat(service.findShelfStatuses(7L, List.of())).isEmpty();
        verifyNoInteractions(userBookRepository);
    }
}
