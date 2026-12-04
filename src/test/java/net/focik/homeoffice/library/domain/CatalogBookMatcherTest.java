package net.focik.homeoffice.library.domain;

import net.focik.homeoffice.library.domain.model.Author;
import net.focik.homeoffice.library.domain.model.Book;
import net.focik.homeoffice.library.domain.model.BookSearchResult;
import net.focik.homeoffice.library.domain.port.secondary.BookRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("CatalogBookMatcher - oznaczanie wyników, które są już w katalogu")
class CatalogBookMatcherTest {

    private final BookRepository repository = mock(BookRepository.class);
    private final CatalogBookMatcher matcher = new CatalogBookMatcher(repository);

    private static Book book(int id, String title, String lastName) {
        return Book.builder().id(id).title(title)
                .authors(Set.of(Author.builder().firstName("X").lastName(lastName).build())).build();
    }

    private static BookSearchResult result(String title, String authors) {
        return new BookSearchResult(title, authors, null, "https://example.com/" + title, "test", null, null);
    }

    @Test
    @DisplayName("ten sam tytuł i nazwisko autora - bookId z katalogu")
    void marksBookWithSameTitleAndAuthor() {
        when(repository.findAllByTitle("Kasacja")).thenReturn(List.of(book(7, "Kasacja", "Mróz")));

        List<BookSearchResult> marked = matcher.markInCatalog(List.of(result("Kasacja", "Remigiusz Mroz")));

        assertThat(marked.get(0).bookId()).isEqualTo(7);
    }

    @Test
    @DisplayName("ten sam tytuł, inny autor - nie jest w katalogu (ten sam obiekt)")
    void sameTitleOtherAuthorIsNotMarked() {
        BookSearchResult candidate = result("Rodzinny interes", "Wojciech Chmielarz");
        when(repository.findAllByTitle("Rodzinny interes")).thenReturn(List.of(book(3, "Rodzinny interes", "Nowak")));

        List<BookSearchResult> marked = matcher.markInCatalog(List.of(candidate));

        assertThat(marked.get(0)).isSameAs(candidate);
        assertThat(marked.get(0).bookId()).isNull();
    }

    @Test
    @DisplayName("powtórzony tytuł - jedno zapytanie do bazy")
    void queriesEachTitleOnce() {
        when(repository.findAllByTitle(anyString())).thenReturn(List.of());

        matcher.markInCatalog(List.of(result("Kasacja", "Mróz"), result("kasacja", "Inny")));

        verify(repository, times(1)).findAllByTitle(anyString());
    }
}
