package net.focik.homeoffice.library.api.dto;

import lombok.*;

@AllArgsConstructor
@NoArgsConstructor
@Data
@ToString
@Builder
public class AuthorDto {
    private Integer id;
    private String firstName;
    private String lastName;
    /** Tylko w {@code GET /author}: książki autora w katalogu i postęp zalogowanego użytkownika (po książkach). */
    private Long bookCount;
    private Long readCount;
    private Long readNowCount;
}
