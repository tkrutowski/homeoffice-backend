package net.focik.homeoffice.library.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@NoArgsConstructor
@AllArgsConstructor
@Data
 @ToString
public class BookstoreDto {
    private Integer id;
    private String name;
    private String url;
    /** Tylko w {@code GET /bookstore}: moje pozycje z tej księgarni - przeczytane i czekające na półce. */
    private Long readCount;
    private Long shelfCount;
}
