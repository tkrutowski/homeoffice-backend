package net.focik.homeoffice.library.domain.port.primary;

import net.focik.homeoffice.library.domain.model.Series;

import net.focik.homeoffice.library.domain.model.SeriesNewVolume;
import net.focik.homeoffice.library.domain.model.SeriesProgress;

import java.util.List;
import java.util.Map;

public interface FindSeriesUseCase {
    Series findSeries(Integer idSeries);

    Series findSeriesByTitle(String name);

    List<Series> getAllSeries();

    /** Id cyklu → postęp zalogowanego użytkownika (cykle bez książek w katalogu pominięte). */
    Map<Integer, SeriesProgress> findSeriesProgress(String userName);

    /** Zapamiętane tomy cyklu spoza katalogu (bez ukrytych). */
    List<SeriesNewVolume> findNewVolumes(Integer idSeries);
}
