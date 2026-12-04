package net.focik.homeoffice.library.domain;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.library.domain.model.Author;
import net.focik.homeoffice.library.domain.model.Book;
import net.focik.homeoffice.library.domain.model.BookSearchResult;
import net.focik.homeoffice.library.domain.port.secondary.BookRepository;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Oznacza kandydatów z wyszukiwania, którzy już są w katalogu ({@link BookSearchResult#bookId()}).
 * Ten sam tytuł (bez wielkości liter, z ujednoliconymi cudzysłowami / myślnikami) i nazwisko któregoś
 * z autorów książki w katalogu występujące w autorach kandydata. Kandydat bez autorów - sam tytuł.
 */
@Component
@RequiredArgsConstructor
class CatalogBookMatcher {

    private final BookRepository bookRepository;

    List<BookSearchResult> markInCatalog(List<BookSearchResult> candidates) {
        if (candidates.isEmpty()) {
            return candidates;
        }
        // jedno zapytanie na tytuł (lista ma do 20 pozycji, tytuły się powtarzają)
        Map<String, List<Book>> byTitle = new HashMap<>();
        return candidates.stream()
                .map(candidate -> {
                    List<Book> sameTitle = byTitle.computeIfAbsent(TitleNormalizer.normalize(candidate.title()),
                            key -> key.isEmpty() ? List.of() : bookRepository.findAllByTitle(candidate.title().trim()));
                    Integer id = sameTitle.stream()
                            .filter(book -> TitleNormalizer.normalize(book.getTitle())
                                    .equals(TitleNormalizer.normalize(candidate.title())))
                            .filter(book -> authorsMatch(book, candidate.authors()))
                            .map(Book::getId)
                            .filter(Objects::nonNull)
                            .findFirst()
                            .orElse(null);
                    return id == null ? candidate : candidate.withBookId(id);
                })
                .toList();
    }

    private static boolean authorsMatch(Book book, String candidateAuthors) {
        String found = SearchText.loose(candidateAuthors);
        if (found.isEmpty() || book.getAuthors() == null || book.getAuthors().isEmpty()) {
            return true;
        }
        String padded = " " + found + " ";
        return book.getAuthors().stream()
                .map(Author::getLastName)
                .map(SearchText::loose)
                .anyMatch(lastName -> !lastName.isEmpty() && padded.contains(" " + lastName + " "));
    }
}
