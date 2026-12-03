package net.focik.homeoffice.library.domain.port.primary;

import net.focik.homeoffice.library.domain.model.Author;
import net.focik.homeoffice.library.domain.model.AuthorProgress;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.Map;

public interface FindAuthorUseCase {
    Author getAuthor(Integer idAuthor);

    List<Author> getAllAuthors();

    Author findAuthorsByFirstAndLastName(String firstName, String lastName);

    Map<Author, Long> getStatistics();

    /** Id autora → postęp zalogowanego użytkownika (autorzy bez książek w katalogu pominięci). */
    Map<Integer, AuthorProgress> findAuthorProgress(String userName);

    Page<Author> findAuthorsAuthorsPageableWithFilters(int page, int size, String sortField, String sortDirection, String globalFilter);
}
