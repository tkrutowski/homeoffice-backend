package net.focik.homeoffice.library.domain.port.primary;

import net.focik.homeoffice.library.domain.model.Series;
import net.focik.homeoffice.library.domain.model.SeriesNewVolume;

import java.util.List;

public interface SaveSeriesUseCase {
    Series addSeries(Series series);

    Series updateSeries(Series series);

    /**
     * Sprawdza źródło cyklu ({@code url}) albo - gdy null - wszystkie obsługiwane źródła cyklu, zapamiętuje
     * tomy spoza katalogu i zwraca aktualną listę nowych tomów.
     */
    List<SeriesNewVolume> checkNewVolumes(Integer idSeries, String url);

    /** Ukrywa nowy tom (nie liczy się do znacznika „nowe”, nie wraca przy sprawdzeniu). */
    void dismissNewVolume(Integer idSeries, Long volumeId);
}
