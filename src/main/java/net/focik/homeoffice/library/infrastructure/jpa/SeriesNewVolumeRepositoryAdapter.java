package net.focik.homeoffice.library.infrastructure.jpa;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.library.domain.model.SeriesNewVolume;
import net.focik.homeoffice.library.domain.port.secondary.SeriesNewVolumeRepository;
import net.focik.homeoffice.library.infrastructure.dto.SeriesNewVolumeDbDto;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class SeriesNewVolumeRepositoryAdapter implements SeriesNewVolumeRepository {

    private final SeriesNewVolumeDtoRepository repository;

    @Override
    public List<SeriesNewVolume> findAllBySeries(Integer seriesId) {
        return repository.findAllBySeriesId(seriesId).stream().map(this::toDomain).toList();
    }

    @Override
    public Optional<SeriesNewVolume> findById(Long id) {
        return repository.findById(id).map(this::toDomain);
    }

    @Override
    public SeriesNewVolume save(SeriesNewVolume volume) {
        return toDomain(repository.save(toDb(volume)));
    }

    @Override
    public void deleteAll(Collection<Long> ids) {
        if (!ids.isEmpty()) repository.deleteAllById(ids);
    }

    @Override
    public void deleteAllBySeries(Integer seriesId) {
        repository.deleteAllBySeriesId(seriesId);
    }

    private SeriesNewVolume toDomain(SeriesNewVolumeDbDto db) {
        return SeriesNewVolume.builder()
                .id(db.getId())
                .seriesId(db.getSeriesId())
                .source(db.getSource())
                .url(db.getUrl())
                .title(db.getTitle())
                .bookInSeriesNo(db.getBookInSeriesNo())
                .cover(db.getCover())
                .authors(db.getAuthors())
                .foundAt(db.getFoundAt())
                .dismissed(db.isDismissed())
                .build();
    }

    private SeriesNewVolumeDbDto toDb(SeriesNewVolume volume) {
        return SeriesNewVolumeDbDto.builder()
                .id(volume.getId())
                .seriesId(volume.getSeriesId())
                .source(volume.getSource())
                .url(volume.getUrl())
                .title(volume.getTitle())
                .bookInSeriesNo(volume.getBookInSeriesNo())
                .cover(volume.getCover())
                .authors(volume.getAuthors())
                .foundAt(volume.getFoundAt())
                .dismissed(volume.isDismissed())
                .build();
    }
}
