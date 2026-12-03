package net.focik.homeoffice.library.api;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.library.api.dto.SeriesDto;
import net.focik.homeoffice.library.api.dto.SeriesNewVolumeDto;
import net.focik.homeoffice.library.domain.model.Series;
import net.focik.homeoffice.library.domain.model.SeriesNewVolume;
import net.focik.homeoffice.library.domain.model.SeriesProgress;
import net.focik.homeoffice.library.domain.port.primary.DeleteSeriesUseCase;
import net.focik.homeoffice.library.domain.port.primary.FindSeriesUseCase;
import net.focik.homeoffice.library.domain.port.primary.SaveSeriesUseCase;
import net.focik.homeoffice.utils.UserHelper;
import org.modelmapper.ModelMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@AllArgsConstructor
@RestController
@RequestMapping("/api/v1/library/series")
public class SeriesController {

    private final FindSeriesUseCase findSeriesUseCase;
    private final SaveSeriesUseCase saveSeriesUseCase;
    private final DeleteSeriesUseCase deleteSeriesUseCase;
    private final ModelMapper mapper;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('LIBRARY_READ_ALL','LIBRARY_READ') or hasRole('ROLE_ADMIN')")
    ResponseEntity<List<SeriesDto>> getAllSeries() {
        log.info("Request to get all series");
        List<Series> allSeries = findSeriesUseCase.getAllSeries();
        if (allSeries.isEmpty()) {
            log.warn("No series found");
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
        log.info("Found {} series", allSeries.size());
        Map<Integer, SeriesProgress> progress = findSeriesUseCase.findSeriesProgress(UserHelper.getUserName());
        return new ResponseEntity<>(allSeries.stream()
                .map(series -> {
                    SeriesDto dto = mapper.map(series, SeriesDto.class);
                    SeriesProgress p = progress.getOrDefault(series.getId(), SeriesProgress.EMPTY);
                    dto.setBookCount(p.bookCount());
                    dto.setReadCount(p.readCount());
                    dto.setReadNowCount(p.readNowCount());
                    return dto;
                })
                .collect(Collectors.toList()), HttpStatus.OK);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('LIBRARY_READ_ALL','LIBRARY_READ') or hasRole('ROLE_ADMIN')")
    ResponseEntity<SeriesDto> getSeries(@PathVariable Integer id) {
        log.info("Request to get series with id: {}", id);
        Series series = findSeriesUseCase.findSeries(id);
        if (series == null) {
            log.warn("No series found with id: {}", id);
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
        log.info("Found series: {}", series);
        SeriesDto dto = mapper.map(series, SeriesDto.class);
        log.info("Mapped found series: {}", dto);
        return new ResponseEntity<>(dto, HttpStatus.OK);
    }

    @PutMapping()
    @PreAuthorize("hasAnyAuthority('LIBRARY_WRITE_ALL','LIBRARY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<SeriesDto> updateSeries(@RequestBody SeriesDto seriesDto) {
        log.info("Request to update series received with data: {}", seriesDto);
        Series updateSeries = mapper.map(seriesDto, Series.class);
        log.debug("Mapped Series DTO to domain object: {}", updateSeries);
        Series updatedSeries = saveSeriesUseCase.updateSeries(updateSeries);
        log.info("Series updated successfully: {}", updatedSeries);
        SeriesDto dto = mapper.map(updatedSeries, SeriesDto.class);
        log.debug("Mapped updated series to DTO: {}", dto);
        return new ResponseEntity<>(dto, HttpStatus.OK);
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('LIBRARY_WRITE_ALL','LIBRARY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<SeriesDto> addAuthor(@RequestBody SeriesDto seriesDto) {
        log.info("Request to add seriesDto: {}", seriesDto);

        Series seriesToAdd =  mapper.map(seriesDto, Series.class);
        log.debug("Mapped Series DTO to domain object: {}", seriesToAdd);

        Series added = saveSeriesUseCase.addSeries(seriesToAdd);
        log.info("Added seriesDto: {}", added);

        SeriesDto dto = mapper.map(added, SeriesDto.class);
        log.debug("Mapped domain object to Series DTO: {}", added);
        return new ResponseEntity<>(dto, HttpStatus.CREATED);

    }

    @GetMapping("/search")
    @PreAuthorize("hasAnyAuthority('LIBRARY_READ_ALL','LIBRARY_READ') or hasRole('ROLE_ADMIN')")
    ResponseEntity<SeriesDto> getCategoryByName(@RequestParam String title) {
        log.info("Request to search series by title: {}", title);
        Series series = findSeriesUseCase.findSeriesByTitle(title);

        if (series == null) {
            log.warn("No series found with title: {}", title);
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
        log.info("Found series matching name: {}", title);
        SeriesDto dto = mapper.map(series, SeriesDto.class);
        log.debug("Mapped domain object to Series DTO: {}", dto);
        return new ResponseEntity<>(dto, HttpStatus.OK);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('LIBRARY_DELETE_ALL','LIBRARY_DELETE')or hasRole('ROLE_ADMIN')")
    public void deleteSeries(@PathVariable Integer id) {
        log.info("Request to delete series with id: {}", id);
        deleteSeriesUseCase.deleteSeries(id);
        log.info("Series deleted successfully with id: {}", id);
    }

    /** Zapamiętane tomy cyklu spoza katalogu (bez ukrytych). */
    @GetMapping("/{id}/new-volumes")
    @PreAuthorize("hasAnyAuthority('LIBRARY_READ_ALL','LIBRARY_READ') or hasRole('ROLE_ADMIN')")
    ResponseEntity<List<SeriesNewVolumeDto>> getNewVolumes(@PathVariable Integer id) {
        return ResponseEntity.ok(toDtos(findSeriesUseCase.findNewVolumes(id)));
    }

    /** Sprawdza źródło {@code url} albo (bez parametru) wszystkie obsługiwane źródła cyklu; zwraca nowe tomy. */
    @PostMapping("/{id}/new-volumes/check")
    @PreAuthorize("hasAnyAuthority('LIBRARY_WRITE_ALL','LIBRARY_WRITE') or hasRole('ROLE_ADMIN')")
    ResponseEntity<List<SeriesNewVolumeDto>> checkNewVolumes(@PathVariable Integer id,
                                                             @RequestParam(name = "url", required = false) String url) {
        log.info("Request to check new volumes of series {} (url: {})", id, url);
        return ResponseEntity.ok(toDtos(saveSeriesUseCase.checkNewVolumes(id, url)));
    }

    /** Ukrywa nowy tom (np. inne wydanie) - przestaje liczyć się do znacznika „nowe”. */
    @DeleteMapping("/{id}/new-volumes/{volumeId}")
    @PreAuthorize("hasAnyAuthority('LIBRARY_WRITE_ALL','LIBRARY_WRITE') or hasRole('ROLE_ADMIN')")
    ResponseEntity<Void> dismissNewVolume(@PathVariable Integer id, @PathVariable Long volumeId) {
        log.info("Request to dismiss new volume {} of series {}", volumeId, id);
        saveSeriesUseCase.dismissNewVolume(id, volumeId);
        return ResponseEntity.noContent().build();
    }

    private static List<SeriesNewVolumeDto> toDtos(List<SeriesNewVolume> volumes) {
        return volumes.stream()
                .map(volume -> SeriesNewVolumeDto.builder()
                        .id(volume.getId())
                        .source(volume.getSource())
                        .url(volume.getUrl())
                        .title(volume.getTitle())
                        .bookInSeriesNo(volume.getBookInSeriesNo())
                        .cover(volume.getCover())
                        .authors(volume.getAuthors())
                        .foundAt(volume.getFoundAt())
                        .build())
                .toList();
    }
}
