package net.focik.homeoffice.library.domain.port.secondary;

import net.focik.homeoffice.library.domain.model.SeriesNewVolume;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SeriesNewVolumeRepository {

    List<SeriesNewVolume> findAllBySeries(Integer seriesId);

    Optional<SeriesNewVolume> findById(Long id);

    SeriesNewVolume save(SeriesNewVolume volume);

    void deleteAll(Collection<Long> ids);

    void deleteAllBySeries(Integer seriesId);
}
