package net.focik.homeoffice.library.domain;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.library.domain.exception.AuthorAlreadyExistException;
import net.focik.homeoffice.library.domain.exception.AuthorCanNotBeDeletedException;
import net.focik.homeoffice.library.domain.exception.AuthorNotFoundException;
import net.focik.homeoffice.library.domain.exception.AuthorNotValidException;
import net.focik.homeoffice.library.domain.model.Author;
import net.focik.homeoffice.library.domain.port.secondary.AuthorRepository;
import net.focik.homeoffice.library.domain.port.secondary.BookRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
class AuthorService {

    private final AuthorRepository authorRepository;
    private final BookRepository bookRepository;

    /**
     * Nowy autor: nazwisko wymagane, imię opcjonalne (pseudonimy, nazwy zbiorowe), spacje uporządkowane.
     * Duplikat (to samo imię i nazwisko bez względu na wielkość liter, polskie znaki i spacje) jest odrzucany.
     */
    public Author addAuthor(Author author) {
        Author clean = cleaned(author, null);
        assertNoDuplicate(clean, null);
        return authorRepository.add(clean);
    }

    public List<Author> findAllAuthors() {
        return authorRepository.findAll();
    }

    public void deleteAuthor(Integer id) {
        Long booksByAuthor = bookRepository.countBooksByAuthorId(id);
        if (booksByAuthor > 0) {
            log.warn("Author with ID {} cannot be deleted — associated books found (count: {}).", id, booksByAuthor);
            throw new AuthorCanNotBeDeletedException("książki. (" + booksByAuthor + ")");
        }
        authorRepository.delete(id);
    }

    public Author updateAuthor(Author author) {
        Author existingAuthor = authorRepository.findById(author.getId())
                .orElseThrow(() -> new AuthorNotFoundException(author.getId()));

        Author updatedAuthor = cleaned(author, existingAuthor.getId());
        // zmiana nazwy na już istniejącego autora dałaby dwa identyczne wpisy
        assertNoDuplicate(updatedAuthor, existingAuthor.getId());

        return authorRepository.update(updatedAuthor)
                .orElseThrow(() -> new AuthorNotFoundException(author.getId()));
    }

    public Author findAuthor(Integer id) {
      return authorRepository.findById(id).orElse(null);
    }

    public Author findAuthorsByFirstAndLastName(String firstName, String lastName) {
        return authorRepository.findByFirstNameAndLastName(firstName, lastName).orElse(null);
    }

    public Page<Author> findAuthorsAuthorsPageableWithFilters(int page, int size, String sortField, String sortDirection, String globalFilter) {
        Pageable pageable;

        if (sortField == null || sortField.isEmpty() || "null".equals(sortField)){
            // Domyślne sortowanie po ID malejąco
            pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        }else {
            Sort.Direction direction = Sort.Direction.fromString(sortDirection);
            pageable = PageRequest.of(page, size, Sort.by(direction, sortField));
        }
        return authorRepository.findAuthorsWithFilters(globalFilter, pageable);
    }

    private static Author cleaned(Author author, Integer id) {
        String lastName = squeeze(author.getLastName());
        if (lastName.isEmpty()) {
            throw new AuthorNotValidException("Podaj nazwisko autora.");
        }
        return Author.builder()
                .id(id == null ? author.getId() : id)
                .firstName(squeeze(author.getFirstName()))
                .lastName(lastName)
                .build();
    }

    private static String squeeze(String text) {
        return text == null ? "" : text.trim().replaceAll("\\s+", " ");
    }

    private static String nameKey(Author author) {
        return SearchText.normalize(squeeze(author.getFirstName()) + " " + squeeze(author.getLastName()));
    }

    /** Porównanie z wszystkimi autorami (kilkaset wierszy) - baza porównuje dokładnie, a „Mroz” = „Mróz”. */
    private void assertNoDuplicate(Author author, Integer ignoredId) {
        String key = nameKey(author);
        boolean exists = authorRepository.findAll().stream()
                .filter(other -> ignoredId == null || !ignoredId.equals(other.getId()))
                .anyMatch(other -> nameKey(other).equals(key));
        if (exists) {
            log.warn("Author '{}' rejected - already exists", key);
            throw new AuthorAlreadyExistException(author);
        }
    }

    public Set<Author> validAuthors(Set<Author> authors) {
        return authors.stream()
                .map(author -> authorRepository.findById(author.getId())
                        .orElseThrow(() -> new AuthorNotFoundException(author.getId())))
                .collect(Collectors.toSet());
    }
}
