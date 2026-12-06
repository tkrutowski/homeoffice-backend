package net.focik.homeoffice.library.domain;

import net.focik.homeoffice.library.domain.exception.CategoryAlreadyExistException;
import net.focik.homeoffice.library.domain.model.Category;
import net.focik.homeoffice.library.domain.port.secondary.BookRepository;
import net.focik.homeoffice.library.domain.port.secondary.CategoryRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
@DisplayName("CategoryService - duplikaty nazw")
class CategoryServiceTest {

    @Mock private CategoryRepository categoryRepository;
    @Mock private BookRepository bookRepository;
    @InjectMocks private CategoryService service;

    private static final List<Category> EXISTING = List.of(
            new Category(1, "Fantastyka naukowa"),
            new Category(2, "Kryminał"));

    @Test
    @DisplayName("nie da się dodać kategorii, która już jest (wielkość liter, polskie znaki, spacje bez znaczenia)")
    void addDuplicate() {
        when(categoryRepository.findAll()).thenReturn(EXISTING);

        assertThatThrownBy(() -> service.addCategory(new Category(null, "  fantastyka   NAUKOWA ")))
                .isInstanceOf(CategoryAlreadyExistException.class);
        assertThatThrownBy(() -> service.addCategory(new Category(null, "kryminal")))
                .isInstanceOf(CategoryAlreadyExistException.class);
        verify(categoryRepository, never()).add(any());
    }

    @Test
    @DisplayName("podobna, ale inna nazwa przechodzi")
    void addSimilar() {
        when(categoryRepository.findAll()).thenReturn(EXISTING);
        Category category = new Category(null, "Kryminały");
        when(categoryRepository.add(category)).thenReturn(new Category(3, "Kryminały"));

        assertThat(service.addCategory(category).getId()).isEqualTo(3);
    }

    @Test
    @DisplayName("zmiana nazwy: ta sama kategoria może zmienić wielkość liter, ale nie nazwę innej")
    void editDuplicate() {
        when(categoryRepository.findAll()).thenReturn(EXISTING);
        when(categoryRepository.findById(2)).thenReturn(Optional.of(new Category(2, "Kryminał")));
        when(categoryRepository.edit(any())).thenAnswer(invocation -> Optional.of(invocation.getArgument(0)));

        assertThat(service.editCategory(new Category(null, "KRYMINAŁ"), 2).getName()).isEqualTo("KRYMINAŁ");
        assertThatThrownBy(() -> service.editCategory(new Category(null, "fantastyka naukowa"), 2))
                .isInstanceOf(CategoryAlreadyExistException.class);
    }
}
