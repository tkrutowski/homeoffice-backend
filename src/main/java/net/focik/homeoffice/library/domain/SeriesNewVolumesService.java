package net.focik.homeoffice.library.domain;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.library.domain.model.Book;
import net.focik.homeoffice.library.domain.model.ScrapedVolume;
import net.focik.homeoffice.library.domain.model.SeriesNewVolume;
import net.focik.homeoffice.library.domain.port.secondary.SeriesNewVolumeRepository;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Zapamiętane tomy cyklu spoza katalogu (tabela {@code library_series_new_volumes}).
 * Każde źródło cyklu ma własne wpisy: sprawdzenie źródła zastępuje tylko jego wpisy, więc wyniki
 * z kilku źródeł się sumują, zamiast nadpisywać.
 */
@Slf4j
@Service
@RequiredArgsConstructor
class SeriesNewVolumesService {

    private static final Comparator<SeriesNewVolume> BY_NUMBER = Comparator
            .comparing((SeriesNewVolume v) -> Optional.ofNullable(v.getBookInSeriesNo()).orElse(""),
                    SeriesNewVolumesService::compareNatural)
            .thenComparing(v -> Optional.ofNullable(v.getTitle()).orElse(""));

    private final SeriesNewVolumeRepository repository;

    /** Widoczne (nieukryte) tomy cyklu, bez powtórzeń z różnych źródeł (po tytule), wg numeru tomu. */
    public List<SeriesNewVolume> findVisible(Integer seriesId) {
        Map<String, SeriesNewVolume> byTitle = new LinkedHashMap<>();
        repository.findAllBySeries(seriesId).stream()
                .filter(volume -> !volume.isDismissed())
                .sorted(Comparator.comparing(SeriesNewVolume::getId))
                .forEach(volume -> byTitle.putIfAbsent(TitleNormalizer.normalize(volume.getTitle()), volume));
        return byTitle.values().stream().sorted(BY_NUMBER).toList();
    }

    public boolean hasVisible(Integer seriesId) {
        return repository.findAllBySeries(seriesId).stream().anyMatch(volume -> !volume.isDismissed());
    }

    /**
     * Wynik sprawdzenia jednego źródła: nowe tomy dopisane, znane zaktualizowane (z zachowaniem „ukryty”),
     * wpisy tego źródła, których nie ma w wyniku (trafiły do katalogu / zniknęły ze źródła) - usunięte.
     */
    public void replaceForSource(Integer seriesId, String sourceUrl, List<ScrapedVolume> found) {
        String source = hostOf(sourceUrl);
        List<SeriesNewVolume> stored = repository.findAllBySeries(seriesId).stream()
                .filter(volume -> source.equals(volume.getSource()))
                .toList();
        Map<String, SeriesNewVolume> storedByUrl = stored.stream()
                .collect(Collectors.toMap(SeriesNewVolume::getUrl, volume -> volume, (a, b) -> a));
        Set<String> foundUrls = new HashSet<>();
        LocalDateTime now = LocalDateTime.now();

        for (ScrapedVolume scraped : found) {
            if (scraped.url() == null || scraped.book() == null || !foundUrls.add(scraped.url())) continue;
            Book book = scraped.book();
            SeriesNewVolume volume = Optional.ofNullable(storedByUrl.get(scraped.url()))
                    .orElseGet(() -> SeriesNewVolume.builder()
                            .seriesId(seriesId)
                            .source(source)
                            .url(scraped.url())
                            .foundAt(now)
                            .build());
            volume.setTitle(truncate(book.getTitle(), 500));
            volume.setBookInSeriesNo(truncate(book.getBookInSeriesNo(), 20));
            volume.setCover(truncate(book.getCover(), 1000));
            volume.setAuthors(truncate(authorsOf(book), 500));
            repository.save(volume);
        }

        List<Long> gone = stored.stream()
                .filter(volume -> !foundUrls.contains(volume.getUrl()))
                .map(SeriesNewVolume::getId)
                .toList();
        repository.deleteAll(gone);
        log.debug("Series {} source {}: {} new volumes stored, {} removed", seriesId, source, foundUrls.size(), gone.size());
    }

    /** Książka o tym tytule trafiła do katalogu - jej wpis (z każdego źródła) przestaje być „nowy”. */
    public boolean removeMatching(Integer seriesId, String title) {
        String normalized = TitleNormalizer.normalize(title);
        if (normalized.isEmpty()) return false;
        List<Long> matching = repository.findAllBySeries(seriesId).stream()
                .filter(volume -> normalized.equals(TitleNormalizer.normalize(volume.getTitle())))
                .map(SeriesNewVolume::getId)
                .toList();
        repository.deleteAll(matching);
        return !matching.isEmpty();
    }

    /** Ukrycie tomu (np. inne wydanie) - także jego odpowiedników z innych źródeł (ten sam tytuł). */
    public boolean dismiss(Integer seriesId, Long volumeId) {
        Optional<SeriesNewVolume> target = repository.findById(volumeId)
                .filter(volume -> Objects.equals(volume.getSeriesId(), seriesId));
        if (target.isEmpty()) return false;
        String normalized = TitleNormalizer.normalize(target.get().getTitle());
        repository.findAllBySeries(seriesId).stream()
                .filter(volume -> volume.getId().equals(volumeId)
                        || normalized.equals(TitleNormalizer.normalize(volume.getTitle())))
                .forEach(volume -> {
                    volume.setDismissed(true);
                    repository.save(volume);
                });
        return true;
    }

    public void deleteAllForSeries(Integer seriesId) {
        repository.deleteAllBySeries(seriesId);
    }

    static String hostOf(String url) {
        try {
            String host = URI.create(url.trim()).getHost();
            if (host != null) return host.toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
        } catch (IllegalArgumentException ignored) {
            // niepoprawny adres - zostaje surowy tekst
        }
        return truncate(url.trim(), 100);
    }

    private static String authorsOf(Book book) {
        if (book.getAuthors() == null) return null;
        return book.getAuthors().stream()
                .map(author -> (Optional.ofNullable(author.getFirstName()).orElse("") + " "
                        + Optional.ofNullable(author.getLastName()).orElse("")).trim())
                .filter(name -> !name.isEmpty())
                .sorted()
                .collect(Collectors.joining(", "));
    }

    private static String truncate(String text, int max) {
        return text == null || text.length() <= max ? text : text.substring(0, max);
    }

    /** Numer tomu to tekst („1.5”, „10”): liczby rosnąco, potem reszta alfabetycznie. */
    static int compareNatural(String a, String b) {
        Double na = parseNumber(a);
        Double nb = parseNumber(b);
        if (na != null && nb != null) return Double.compare(na, nb);
        if (na != null) return -1;
        if (nb != null) return 1;
        return a.compareToIgnoreCase(b);
    }

    private static Double parseNumber(String text) {
        try {
            return text == null || text.isBlank() ? null : Double.parseDouble(text.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
