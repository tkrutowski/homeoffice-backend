package net.focik.homeoffice.library.infrastructure.jpa;

import net.focik.homeoffice.library.infrastructure.dto.SeriesNewVolumeDbDto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

interface SeriesNewVolumeDtoRepository extends JpaRepository<SeriesNewVolumeDbDto, Long> {

    List<SeriesNewVolumeDbDto> findAllBySeriesId(Integer seriesId);

    @Transactional
    void deleteAllBySeriesId(Integer seriesId);
}
