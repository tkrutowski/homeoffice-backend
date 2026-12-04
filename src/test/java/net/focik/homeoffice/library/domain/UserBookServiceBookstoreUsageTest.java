package net.focik.homeoffice.library.domain;

import net.focik.homeoffice.library.domain.model.BookstoreUsage;
import net.focik.homeoffice.library.domain.model.ReadingStatus;
import net.focik.homeoffice.library.domain.port.secondary.UserBookRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserBookService - pozycje wg księgarni")
class UserBookServiceBookstoreUsageTest {

    @Mock
    private UserBookRepository userBookRepository;

    @InjectMocks
    private UserBookService service;

    @Test
    @DisplayName("przeczytane osobno, Poczekalnia + Czytam razem jako „na półce”")
    void splitsReadAndWaiting() {
        when(userBookRepository.countByBookstoreAndStatus(7L)).thenReturn(Map.of(
                1, Map.of(ReadingStatus.READ, 128L, ReadingStatus.NOT_READ, 5L, ReadingStatus.READ_NOW, 1L),
                2, Map.of(ReadingStatus.NOT_READ, 3L)));

        assertThat(service.findBookstoreUsage(7L)).containsExactlyInAnyOrderEntriesOf(Map.of(
                1, new BookstoreUsage(128, 6),
                2, new BookstoreUsage(0, 3)));
    }
}
