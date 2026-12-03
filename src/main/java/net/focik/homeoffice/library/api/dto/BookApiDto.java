package net.focik.homeoffice.library.api.dto;

import lombok.*;
import net.focik.homeoffice.library.domain.model.BookDto;
import net.focik.homeoffice.library.domain.model.ReadingStatus;

import java.util.List;

@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@ToString
@Builder
public class BookApiDto implements BookDto {

    private Integer id;
    private SeriesDto series;
    private List<AuthorDto> authors;
    private List<CategoryDto> categories;
    private String title;
    private String description;
    private String cover;
    private String bookInSeriesNo;
    /**
     * Tylko w odpowiedzi {@code GET /book/page}: najważniejszy status tej książki na półce zalogowanego
     * użytkownika (READ_NOW > NOT_READ > READ) albo null, gdy jej tam nie ma. Ignorowane przy zapisie.
     */
    private ReadingStatus shelfStatus;
}
