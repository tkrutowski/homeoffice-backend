package net.focik.homeoffice.library.domain;

import net.focik.homeoffice.library.domain.model.Book;
import net.focik.homeoffice.library.domain.model.ScrapedVolume;
import net.focik.homeoffice.library.domain.model.SeriesNewVolume;
import net.focik.homeoffice.library.domain.port.secondary.SeriesNewVolumeRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SeriesNewVolumesService - tomy cyklu spoza katalogu")
class SeriesNewVolumesServiceTest {

    private static final String LUBIMY = "https://lubimyczytac.pl/cykl/1/expanse";
    private static final String LEGIMI = "https://www.legimi.pl/seria/expanse";

    private final InMemoryRepository repository = new InMemoryRepository();
    private final SeriesNewVolumesService service = new SeriesNewVolumesService(repository);

    private static ScrapedVolume volume(String url, String title, String no) {
        return new ScrapedVolume(url, Book.builder().title(title).bookInSeriesNo(no).authors(Set.of()).build());
    }

    @Test
    @DisplayName("wyniki z różnych źródeł się sumują, a lista nie powtarza tego samego tytułu")
    void sourcesAddUp() {
        service.replaceForSource(1, LUBIMY, List.of(volume("https://lubimyczytac.pl/ksiazka/9", "Upadek Lewiatana", "9")));
        service.replaceForSource(1, LEGIMI, List.of(
                volume("https://www.legimi.pl/ebook-upadek", "Upadek Lewiatana", "9"),
                volume("https://www.legimi.pl/ebook-memory", "Memory's Legion", "9.5")));

        assertThat(service.findVisible(1)).extracting(SeriesNewVolume::getTitle)
                .containsExactly("Upadek Lewiatana", "Memory's Legion");
        assertThat(service.hasVisible(1)).isTrue();
    }

    @Test
    @DisplayName("ponowne sprawdzenie źródła usuwa jego tomy, których już nie zwraca; innych źródeł nie rusza")
    void recheckReplacesOnlyThatSource() {
        service.replaceForSource(1, LUBIMY, List.of(volume("https://lubimyczytac.pl/ksiazka/9", "Upadek Lewiatana", "9")));
        service.replaceForSource(1, LEGIMI, List.of(volume("https://www.legimi.pl/ebook-memory", "Memory's Legion", "9.5")));

        service.replaceForSource(1, LUBIMY, List.of());

        assertThat(service.findVisible(1)).extracting(SeriesNewVolume::getTitle).containsExactly("Memory's Legion");
    }

    @Test
    @DisplayName("książka dodana do katalogu usuwa tom ze wszystkich źródeł (porównanie całych tytułów)")
    void bookAddedToCatalogRemovesVolume() {
        service.replaceForSource(1, LUBIMY, List.of(
                volume("https://lubimyczytac.pl/ksiazka/9", "Upadek Lewiatana", "9"),
                volume("https://lubimyczytac.pl/ksiazka/1", "Upadek", "1")));

        assertThat(service.removeMatching(1, "upadek  lewiatana")).isTrue();

        assertThat(service.findVisible(1)).extracting(SeriesNewVolume::getTitle).containsExactly("Upadek");
    }

    @Test
    @DisplayName("ukryty tom nie liczy się do „nowe” i nie wraca przy kolejnym sprawdzeniu")
    void dismissedStaysHidden() {
        service.replaceForSource(1, LUBIMY, List.of(volume("https://lubimyczytac.pl/ksiazka/9", "Upadek Lewiatana", "9")));
        Long id = service.findVisible(1).getFirst().getId();

        assertThat(service.dismiss(1, id)).isTrue();
        service.replaceForSource(1, LUBIMY, List.of(volume("https://lubimyczytac.pl/ksiazka/9", "Upadek Lewiatana", "9")));

        assertThat(service.findVisible(1)).isEmpty();
        assertThat(service.hasVisible(1)).isFalse();
    }

    @Test
    @DisplayName("tom innego cyklu nie da się ukryć przez ten cykl")
    void dismissChecksSeries() {
        service.replaceForSource(2, LUBIMY, List.of(volume("https://lubimyczytac.pl/ksiazka/5", "Inny", "1")));
        Long id = service.findVisible(2).getFirst().getId();

        assertThat(service.dismiss(1, id)).isFalse();
        assertThat(service.hasVisible(2)).isTrue();
    }

    @Test
    @DisplayName("numery tomów sortowane jak liczby („10” po „9.5”)")
    void naturalOrder() {
        assertThat(SeriesNewVolumesService.compareNatural("10", "9.5")).isPositive();
        assertThat(SeriesNewVolumesService.compareNatural("2", "a")).isNegative();
    }

    private static final class InMemoryRepository implements SeriesNewVolumeRepository {
        private final Map<Long, SeriesNewVolume> rows = new LinkedHashMap<>();
        private long nextId = 1;

        @Override
        public List<SeriesNewVolume> findAllBySeries(Integer seriesId) {
            return rows.values().stream()
                    .filter(v -> Objects.equals(v.getSeriesId(), seriesId))
                    .map(InMemoryRepository::copy)
                    .toList();
        }

        @Override
        public Optional<SeriesNewVolume> findById(Long id) {
            return Optional.ofNullable(rows.get(id)).map(InMemoryRepository::copy);
        }

        @Override
        public SeriesNewVolume save(SeriesNewVolume volume) {
            SeriesNewVolume stored = copy(volume);
            if (stored.getId() == null) stored.setId(nextId++);
            rows.put(stored.getId(), stored);
            return copy(stored);
        }

        @Override
        public void deleteAll(Collection<Long> ids) {
            ids.forEach(rows::remove);
        }

        @Override
        public void deleteAllBySeries(Integer seriesId) {
            rows.values().removeIf(v -> Objects.equals(v.getSeriesId(), seriesId));
        }

        private static SeriesNewVolume copy(SeriesNewVolume v) {
            return v.toBuilder().build();
        }
    }
}
