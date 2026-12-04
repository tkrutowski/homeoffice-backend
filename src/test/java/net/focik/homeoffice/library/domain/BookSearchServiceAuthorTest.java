package net.focik.homeoffice.library.domain;

import net.focik.homeoffice.library.domain.model.BookSearchResult;
import net.focik.homeoffice.library.domain.port.primary.SearchSeriesUseCase;
import net.focik.homeoffice.library.domain.port.secondary.BookQueryExtractorPort;
import net.focik.homeoffice.library.domain.port.secondary.BookRepository;
import net.focik.homeoffice.library.domain.port.secondary.BookSearchPort;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("BookSearchService - książki autora (bez tytułu)")
class BookSearchServiceAuthorTest {

    private static BookSearchResult result(String title, String authors) {
        return new BookSearchResult(title, authors, null, "https://x/" + title, "lubimyczytac", null, null);
    }

    @Test
    @DisplayName("zostają tylko książki, których autorzy zawierają nazwisko; bez powtórzeń")
    void keepsOnlyBooksWithSurname() {
        BookSearchPort port = new BookSearchPort() {
            @Override
            public List<BookSearchResult> search(String title, String author) {
                return List.of(
                        result("Kasacja", "Remigiusz Mróz"),
                        result("Zaginięcie", "Remigiusz Mróz"),
                        result("Kasacja", "Remigiusz Mróz"),
                        result("Remigiusz i przyjaciele", "Jan Kowalski"));
            }

            @Override
            public String sourceName() {
                return "test";
            }
        };
        BookSearchService service = new BookSearchService(List.of(port), mock(BookQueryExtractorPort.class),
                mock(SearchSeriesUseCase.class), new CatalogBookMatcher(mock(BookRepository.class)));

        assertThat(service.searchBooksByAuthor("Remigiusz Mróz"))
                .extracting(BookSearchResult::title)
                .containsExactly("Kasacja", "Zaginięcie");
    }
}
