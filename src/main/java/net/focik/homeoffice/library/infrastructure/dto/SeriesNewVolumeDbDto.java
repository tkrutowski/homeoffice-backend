package net.focik.homeoffice.library.infrastructure.dto;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Builder
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@Entity
@ToString
@Table(name = "library_series_new_volumes")
public class SeriesNewVolumeDbDto {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "id_series")
    private Integer seriesId;
    private String source;
    private String url;
    private String title;
    @Column(name = "book_in_series_no")
    private String bookInSeriesNo;
    private String cover;
    private String authors;
    @Column(name = "found_at")
    private LocalDateTime foundAt;
    private boolean dismissed;
}
