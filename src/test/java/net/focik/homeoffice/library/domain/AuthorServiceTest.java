package net.focik.homeoffice.library.domain;

import net.focik.homeoffice.library.domain.exception.AuthorAlreadyExistException;
import net.focik.homeoffice.library.domain.exception.AuthorCanNotBeDeletedException;
import net.focik.homeoffice.library.domain.exception.AuthorNotValidException;
import net.focik.homeoffice.library.domain.model.Author;
import net.focik.homeoffice.library.domain.port.secondary.AuthorRepository;
import net.focik.homeoffice.library.domain.port.secondary.BookRepository;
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
@DisplayName("AuthorService - dodawanie, edycja, usuwanie")
class AuthorServiceTest {

    @Mock private AuthorRepository authorRepository;
    @Mock private BookRepository bookRepository;
    @InjectMocks private AuthorService service;

    private static Author author(Integer id, String first, String last) {
        return Author.builder().id(id).firstName(first).lastName(last).build();
    }

    @Test
    @DisplayName("nie da się dodać autora, który już jest (wielkość liter, polskie znaki, spacje bez znaczenia)")
    void rejectsDuplicateOnAdd() {
        when(authorRepository.findAll()).thenReturn(List.of(author(1, "Remigiusz", "Mróz")));

        assertThatThrownBy(() -> service.addAuthor(author(0, " remigiusz ", "MROZ")))
                .isInstanceOf(AuthorAlreadyExistException.class)
                .hasMessageContaining("Taki autor już jest");
        verify(authorRepository, never()).add(any());
    }

    @Test
    @DisplayName("nowy autor bez imienia jest dozwolony, spacje uporządkowane; bez nazwiska - błąd")
    void firstNameOptionalLastNameRequired() {
        when(authorRepository.findAll()).thenReturn(List.of());
        when(authorRepository.add(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Author saved = service.addAuthor(author(0, null, "  Le   Guin "));

        assertThat(saved.getFirstName()).isEmpty();
        assertThat(saved.getLastName()).isEqualTo("Le Guin");
        assertThatThrownBy(() -> service.addAuthor(author(0, "Jan", "  ")))
                .isInstanceOf(AuthorNotValidException.class);
    }

    @Test
    @DisplayName("zmiana nazwy na innego istniejącego autora jest odrzucana, poprawka własnej - nie")
    void rejectsRenameToExistingAuthor() {
        when(authorRepository.findById(2)).thenReturn(Optional.of(author(2, "Remigiusz", "Mroz")));
        when(authorRepository.findAll()).thenReturn(List.of(author(1, "Lee", "Child"), author(2, "Remigiusz", "Mroz")));
        when(authorRepository.update(any())).thenAnswer(invocation -> Optional.of(invocation.getArgument(0)));

        assertThatThrownBy(() -> service.updateAuthor(author(2, "Lee", "Child")))
                .isInstanceOf(AuthorAlreadyExistException.class);

        service.updateAuthor(author(2, "Remigiusz", "Mróz"));
        ArgumentCaptor<Author> captor = ArgumentCaptor.forClass(Author.class);
        verify(authorRepository).update(captor.capture());
        assertThat(captor.getValue().getLastName()).isEqualTo("Mróz");
    }

    @Test
    @DisplayName("autora z książkami nie da się usunąć")
    void cannotDeleteAuthorWithBooks() {
        when(bookRepository.countBooksByAuthorId(5)).thenReturn(3L);

        assertThatThrownBy(() -> service.deleteAuthor(5)).isInstanceOf(AuthorCanNotBeDeletedException.class);
        verify(authorRepository, never()).delete(any());
    }

    @Test
    @DisplayName("autor bez książek jest usuwany")
    void deletesAuthorWithoutBooks() {
        when(bookRepository.countBooksByAuthorId(5)).thenReturn(0L);

        service.deleteAuthor(5);

        verify(authorRepository).delete(5);
    }
}
