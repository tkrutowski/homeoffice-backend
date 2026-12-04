package net.focik.homeoffice.library.domain;

import net.focik.homeoffice.library.domain.exception.BookQueryExtractionException;
import net.focik.homeoffice.library.domain.model.BookQuery;
import net.focik.homeoffice.library.domain.model.BookSearchResult;
import net.focik.homeoffice.library.domain.model.BookQueryIntent;
import net.focik.homeoffice.library.domain.model.BookTextSearchResult;
import net.focik.homeoffice.library.domain.model.SeriesAnswer;
import net.focik.homeoffice.library.domain.model.SeriesAnswerStatus;
import net.focik.homeoffice.library.domain.model.EditionType;
import net.focik.homeoffice.library.domain.model.OwnershipStatus;
import net.focik.homeoffice.library.domain.port.primary.SearchSeriesUseCase;
import net.focik.homeoffice.library.domain.port.secondary.BookQueryExtractorPort;
import net.focik.homeoffice.library.domain.port.secondary.BookRepository;
import net.focik.homeoffice.library.domain.port.secondary.BookSearchPort;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookSearchServiceTest {

    private static BookSearchResult result(String title, String authors, String source) {
        return new BookSearchResult(title, authors, null, "https://x/" + source + "/" + title, source, null, null);
    }

    private static BookSearchPort port(String name, List<BookSearchResult> results) {
        return new BookSearchPort() {
            public String sourceName() { return name; }
            public List<BookSearchResult> search(String title, String author) { return results; }
        };
    }

    private static BookSearchPort failingPort() {
        return new BookSearchPort() {
            public String sourceName() { return "broken"; }
            public List<BookSearchResult> search(String title, String author) {
                throw new IllegalStateException("403 Cloudflare");
            }
        };
    }

    /** Ekstraktor, który nie powinien być wołany (testy wyszukiwania po tytule/autorze). */
    private static BookQueryExtractorPort unusedExtractor() {
        return new BookQueryExtractorPort() {
            public BookQuery extract(String text) {
                throw new AssertionError("extractor should not be called");
            }

            public BookQuery extractFromImage(byte[] image, String mimeType) {
                throw new AssertionError("extractor should not be called");
            }
        };
    }

    private static final String USER = "tomek";

    /** Serwis cykli, który nie powinien być wołany (testy pojedynczych książek). */
    private static SearchSeriesUseCase unusedSeriesUseCase() {
        return (intent, seriesName, userName) -> {
            throw new AssertionError("series use case should not be called");
        };
    }

    /** Pusty katalog - żaden kandydat nie dostaje bookId. */
    private static CatalogBookMatcher noCatalog() {
        return new CatalogBookMatcher(org.mockito.Mockito.mock(BookRepository.class));
    }

    private static BookSearchService newService(List<BookSearchPort> ports, BookQueryExtractorPort extractor) {
        return new BookSearchService(ports, extractor, unusedSeriesUseCase(), noCatalog());
    }

    private static BookSearchService service(BookSearchPort... ports) {
        return newService(List.of(ports), unusedExtractor());
    }

    @Test
    void blankTitleReturnsEmptyWithoutCallingSources() {
        BookSearchService service = service(failingPort());

        assertTrue(service.searchBooks("  ", "Chmielarz").isEmpty());
        assertTrue(service.searchBooks(null, null).isEmpty());
    }

    @Test
    void failingSourceDoesNotBreakOthers() {
        BookSearchService service = service(
                failingPort(),
                port("a", List.of(result("Rodzinny interes", "Wojciech Chmielarz", "a"))));

        List<BookSearchResult> found = service.searchBooks("Rodzinny interes", "Chmielarz");

        assertEquals(1, found.size());
        assertEquals("a", found.get(0).source());
    }

    @Test
    void exactTitleAndAuthorOutranksPartialMatch() {
        BookSearchService service = service(port("a", List.of(
                result("Rodzinny interes. Wydanie specjalne", "Ktoś Inny", "a"),
                result("Rodzinny interes", "Wojciech Chmielarz", "a"))));

        List<BookSearchResult> found = service.searchBooks("Rodzinny interes", "Chmielarz");

        assertEquals("Rodzinny interes", found.get(0).title());
    }

    @Test
    void matchingIgnoresCaseAndPolishDiacritics() {
        BookSearchService service = service(port("a", List.of(
                result("Inna książka", "Ktoś", "a"),
                result("Żółć", "Łukasz Źródło", "a"))));

        List<BookSearchResult> found = service.searchBooks("zolc", "lukasz");

        assertEquals("Żółć", found.get(0).title());
    }

    @Test
    void duplicateFromTwoSourcesKeepsFirstSource() {
        BookSearchService service = service(
                port("first", List.of(result("Rodzinny interes", "Wojciech Chmielarz", "first"))),
                port("second", List.of(result("rodzinny interes", "wojciech chmielarz", "second"))));

        List<BookSearchResult> found = service.searchBooks("Rodzinny interes", "");

        assertEquals(1, found.size());
        assertEquals("first", found.get(0).source());
    }

    @Test
    void limitsResultsToTen() {
        List<BookSearchResult> many = IntStream.range(0, 25)
                .mapToObj(i -> result("Tytuł " + i, "Autor", "a"))
                .toList();
        BookSearchService service = service(port("a", many));

        assertEquals(10, service.searchBooks("Tytuł", "").size());
    }

    // --- wyszukiwanie z wolnego tekstu ---

    /** Ekstraktor zwracający z góry zadane zapytanie i zapamiętujący, z jakim tekstem go wołano. */
    private static class FakeExtractor implements BookQueryExtractorPort {
        final List<String> calls = new ArrayList<>();
        final List<String> imageCalls = new ArrayList<>();
        private final BookQuery query;

        FakeExtractor(BookQuery query) {
            this.query = query;
        }

        public BookQuery extract(String text) {
            calls.add(text);
            return query;
        }

        public BookQuery extractFromImage(byte[] image, String mimeType) {
            imageCalls.add(mimeType);
            return query;
        }
    }

    @Test
    void textSearchSearchesWithExtractedTitleAndAuthorAndReturnsQuery() {
        BookQuery query = new BookQuery("Rodzinny interes", "Chmielarz", EditionType.AUDIOBOOK, OwnershipStatus.WANT);
        FakeExtractor extractor = new FakeExtractor(query);
        BookSearchService service = newService(
                List.of(port("a", List.of(
                        result("Coś innego", "Ktoś", "a"),
                        result("Rodzinny interes", "Wojciech Chmielarz", "a")))),
                extractor);

        BookTextSearchResult found = service.searchBooksByText("  znajdź mi audiobook rodzinny interes autora chmielarz ", USER);

        assertSame(query, found.query());
        assertEquals("Rodzinny interes", found.candidates().get(0).title());
        assertSame(found.candidates().get(0), found.bestMatch());
        assertEquals(List.of("znajdź mi audiobook rodzinny interes autora chmielarz"), extractor.calls);
    }

    @Test
    void textSearchWithBlankTextDoesNotCallExtractor() {
        BookSearchService service = newService(List.of(failingPort()), unusedExtractor());

        BookTextSearchResult found = service.searchBooksByText("   ", USER);

        assertTrue(found.candidates().isEmpty());
        assertTrue(!found.query().hasTitle());
        assertTrue(service.searchBooksByText(null, USER).candidates().isEmpty());
    }

    @Test
    void textSearchWithoutTitleAndAuthorReturnsNoCandidatesAndSkipsSources() {
        // sam autor (bez tytułu) szuka jego książek - patrz BookSearchServiceAuthorTest
        BookQuery noTitle = new BookQuery(null, null, null, null);
        BookSearchService service = newService(
                List.of(new BookSearchPort() {
                    public String sourceName() { return "must-not-be-called"; }
                    public List<BookSearchResult> search(String title, String author) {
                        throw new AssertionError("sources should not be called without a title");
                    }
                }),
                new FakeExtractor(noTitle));

        BookTextSearchResult found = service.searchBooksByText("coś tam autora chmielarz", USER);

        assertSame(noTitle, found.query());
        assertTrue(found.candidates().isEmpty());
    }

    @Test
    void textSearchPropagatesExtractionFailure() {
        BookSearchService service = newService(List.of(port("a", List.of())), failingExtractor());

        assertThrows(BookQueryExtractionException.class, () -> service.searchBooksByText("cokolwiek", USER));
    }

    private static BookQueryExtractorPort failingExtractor() {
        return new BookQueryExtractorPort() {
            public BookQuery extract(String text) {
                throw new BookQueryExtractionException("Nie udało się zrozumieć zapytania", new RuntimeException("AI down"));
            }

            public BookQuery extractFromImage(byte[] image, String mimeType) {
                throw new BookQueryExtractionException("Nie udało się odczytać książki ze zdjęcia", new RuntimeException("AI down"));
            }
        };
    }

    // --- wyszukiwanie ze zdjęcia okładki ---

    private static final byte[] IMAGE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};

    @Test
    void imageSearchSearchesWithTitleAndAuthorReadFromCover() {
        FakeExtractor extractor = new FakeExtractor(new BookQuery("Rodzinny interes", "Wojciech Chmielarz", null, null));
        BookSearchService service = newService(List.of(port("a", List.of(ROSLUND, CHMIELARZ, AVENGERS))), extractor);

        BookTextSearchResult found = service.searchBooksByImage(IMAGE, "image/jpeg");

        assertEquals(List.of("image/jpeg"), extractor.imageCalls);
        assertEquals(BookQueryIntent.FIND_BOOK, found.query().intent());
        assertSame(CHMIELARZ, found.candidates().get(0));
        assertSame(CHMIELARZ, found.bestMatch());
        assertNull(found.series());
    }

    @Test
    void imageWithoutReadableTitleGivesEmptyCandidatesWithoutCallingSources() {
        FakeExtractor extractor = new FakeExtractor(BookQuery.empty());
        BookSearchService service = newService(List.of(failingPort()), extractor);

        BookTextSearchResult found = service.searchBooksByImage(IMAGE, "image/png");

        assertTrue(found.candidates().isEmpty());
        assertNull(found.bestMatch());
    }

    @Test
    void emptyImageIsNotSentToExtractor() {
        BookSearchService service = service(failingPort());

        assertTrue(service.searchBooksByImage(new byte[0], "image/jpeg").candidates().isEmpty());
        assertTrue(service.searchBooksByImage(null, "image/jpeg").candidates().isEmpty());
    }

    @Test
    void imageSearchPropagatesExtractionFailure() {
        BookSearchService service = newService(List.of(port("a", List.of())), failingExtractor());

        assertThrows(BookQueryExtractionException.class, () -> service.searchBooksByImage(IMAGE, "image/jpeg"));
    }

    // --- bestMatch ---

    private static final BookSearchResult CHMIELARZ = result("Rodzinny interes", "Wojciech Chmielarz", "a");
    private static final BookSearchResult ROSLUND = result("Rodzinny interes", "Anders Roslund, Stefan Thunberg", "a");
    private static final BookSearchResult AVENGERS = result("Avengers: Rodzinny interes", "Mark Waid", "a");

    private static BookTextSearchResult textSearch(String title, String author, BookSearchResult... found) {
        BookSearchService service = newService(
                List.of(port("a", List.of(found))),
                new FakeExtractor(new BookQuery(title, author, null, null)));
        return service.searchBooksByText("dowolny tekst", USER);
    }

    @Test
    void bestMatchIsSetWhenExactTitleAndAuthorMatchAndNextIsWorse() {
        BookTextSearchResult found = textSearch("Rodzinny interes", "Chmielarz", AVENGERS, ROSLUND, CHMIELARZ);

        assertSame(CHMIELARZ, found.bestMatch());
        assertSame(CHMIELARZ, found.candidates().get(0));
        assertEquals(3, found.candidates().size());
    }

    @Test
    void bestMatchIsNullWithoutAuthorWhenSeveralBooksHaveTheExactTitle() {
        // "Rodzinny interes" bez autora to dwie różne książki - to użytkownik ma wybrać
        BookTextSearchResult found = textSearch("Rodzinny interes", null, CHMIELARZ, ROSLUND, AVENGERS);

        assertNull(found.bestMatch());
        assertEquals(3, found.candidates().size());
    }

    @Test
    void bestMatchIsSetWithoutAuthorWhenExactTitleIsUnique() {
        BookTextSearchResult found = textSearch("Rodzinny interes", null, AVENGERS, CHMIELARZ);

        assertSame(CHMIELARZ, found.bestMatch());
    }

    @Test
    void bestMatchIsNullWhenAuthorGivenButDoesNotMatchTopResult() {
        // literówka w nazwisku: lepiej pokazać listę niż zgadywać
        BookTextSearchResult found = textSearch("Rodzinny interes", "Chmielasz", CHMIELARZ, AVENGERS);

        assertNull(found.bestMatch());
        assertEquals(2, found.candidates().size());
    }

    @Test
    void bestMatchIsNullWhenTitleIsOnlyContainedNotExact() {
        BookTextSearchResult found = textSearch("Rodzinny interes", null, AVENGERS);

        assertNull(found.bestMatch());
    }

    @Test
    void bestMatchIsNullWhenNothingFoundOrNoTitleRecognized() {
        assertNull(textSearch("Nieistniejąca książka", "Nikt").bestMatch());
        assertNull(textSearch(null, "Chmielarz", CHMIELARZ).bestMatch());
    }

    // --- intencje dotyczące cyklu ---

    private static BookSearchService seriesService(BookQuery query, SearchSeriesUseCase seriesUseCase) {
        return new BookSearchService(List.of(failingPort()), new FakeExtractor(query), seriesUseCase, noCatalog());
    }

    @Test
    void seriesIntentIsRoutedToSeriesUseCaseWithSeriesNameAndUser() {
        BookQuery query = new BookQuery(null, null, null, null, BookQueryIntent.SERIES_NEXT, "Bezimienny");
        SeriesAnswer answer = SeriesAnswer.of(SeriesAnswerStatus.OK, "Bezimienny");
        List<Object> calls = new ArrayList<>();
        BookSearchService service = seriesService(query, (intent, seriesName, userName) -> {
            calls.add(List.of(intent, seriesName, userName));
            return answer;
        });

        BookTextSearchResult found = service.searchBooksByText("znajdź następną z cyklu bezimienny", USER);

        assertSame(query, found.query());
        assertSame(answer, found.series());
        assertTrue(found.candidates().isEmpty());
        assertNull(found.bestMatch());
        assertEquals(List.of(List.of(BookQueryIntent.SERIES_NEXT, "Bezimienny", USER)), calls);
    }

    @Test
    void seriesIntentWithoutSeriesNameDoesNotCallSeriesUseCase() {
        BookQuery query = new BookQuery(null, null, null, null, BookQueryIntent.SERIES_ALL, null);
        BookSearchService service = seriesService(query, unusedSeriesUseCase());

        BookTextSearchResult found = service.searchBooksByText("znajdź wszystkie książki z cyklu", USER);

        assertEquals(SeriesAnswerStatus.SERIES_NAME_MISSING, found.series().status());
        assertTrue(found.candidates().isEmpty());
    }

    @Test
    void findBookIntentNeverCallsSeriesUseCase() {
        BookQuery query = new BookQuery("Rodzinny interes", "Chmielarz", null, null);
        BookSearchService service = new BookSearchService(
                List.of(port("a", List.of(CHMIELARZ))), new FakeExtractor(query), unusedSeriesUseCase(), noCatalog());

        BookTextSearchResult found = service.searchBooksByText("znajdź rodzinny interes chmielarz", USER);

        assertNull(found.series());
        assertSame(CHMIELARZ, found.bestMatch());
    }
}
