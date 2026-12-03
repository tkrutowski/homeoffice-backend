package net.focik.homeoffice.library.domain;

import net.focik.homeoffice.library.domain.model.AuthorProgress;
import net.focik.homeoffice.library.domain.model.ReadingStatus;
import net.focik.homeoffice.userservice.domain.AppUser;
import net.focik.homeoffice.userservice.domain.UserFacade;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("LibraryFacade - autorzy")
class LibraryFacadeAuthorTest {

    @Mock private UserFacade userFacade;
    @Mock private BookService bookService;
    @Mock private BookScraperService scraperService;
    @Mock private SeriesService seriesService;
    @Mock private UserBookService userBookService;
    @Mock private BookstoreService bookstoreService;
    @Mock private AuthorService authorService;
    @Mock private CategoryService categoryService;
    @Mock private AudiobookAvailabilityService audiobookAvailabilityService;
    @Mock private SeriesNewVolumesService seriesNewVolumesService;

    private LibraryFacade facade;

    @BeforeEach
    void setUp() {
        facade = new LibraryFacade(userFacade, bookService, scraperService, seriesService, userBookService,
                bookstoreService, authorService, categoryService, audiobookAvailabilityService, seriesNewVolumesService);
    }

    @Test
    @DisplayName("postęp autora: książki w katalogu + przeczytane i czytane przez użytkownika")
    void combinesCatalogAndShelfCounts() {
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(7L);
        when(userFacade.findUserByUsername("tomek")).thenReturn(user);
        when(bookService.countBooksByAuthor()).thenReturn(Map.of(10, 14L, 11, 2L));
        when(userBookService.countBooksByAuthorAndStatus(7L)).thenReturn(Map.of(
                10, Map.of(ReadingStatus.READ, 6L, ReadingStatus.READ_NOW, 1L)));

        assertThat(facade.findAuthorProgress("tomek")).containsExactlyInAnyOrderEntriesOf(Map.of(
                10, new AuthorProgress(14, 6, 1),
                11, new AuthorProgress(2, 0, 0)));
    }

    @Test
    @DisplayName("usunięcie autora bez książek kończy się bez wyjątku (wcześniej zawsze był błąd)")
    void deleteAuthorWithoutBooksSucceeds() {
        assertThatCode(() -> facade.deleteAuthor(5)).doesNotThrowAnyException();
        verify(authorService).deleteAuthor(5);
    }
}
