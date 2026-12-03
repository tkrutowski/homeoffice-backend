package net.focik.homeoffice.library.domain;

import net.focik.homeoffice.library.domain.model.ReadingStatus;
import net.focik.homeoffice.library.domain.model.SeriesProgress;
import net.focik.homeoffice.userservice.domain.AppUser;
import net.focik.homeoffice.userservice.domain.UserFacade;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("LibraryFacade - postęp w cyklach")
class LibraryFacadeSeriesProgressTest {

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

    @Test
    @DisplayName("łączy liczbę książek w katalogu z przeczytanymi i czytanymi; cykl bez pozycji ma zera")
    void combinesCatalogAndShelfCounts() {
        LibraryFacade facade = new LibraryFacade(userFacade, bookService, scraperService, seriesService, userBookService,
                bookstoreService, authorService, categoryService, audiobookAvailabilityService, seriesNewVolumesService);
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(7L);
        when(userFacade.findUserByUsername("tomek")).thenReturn(user);
        when(bookService.countBooksBySeries()).thenReturn(Map.of(1, 9L, 2, 4L));
        when(userBookService.countBooksBySeriesAndStatus(7L)).thenReturn(Map.of(
                1, Map.of(ReadingStatus.READ, 5L, ReadingStatus.READ_NOW, 1L, ReadingStatus.NOT_READ, 1L)));

        Map<Integer, SeriesProgress> result = facade.findSeriesProgress("tomek");

        assertThat(result).containsExactlyInAnyOrderEntriesOf(Map.of(
                1, new SeriesProgress(9, 5, 1),
                2, new SeriesProgress(4, 0, 0)));
    }
}
