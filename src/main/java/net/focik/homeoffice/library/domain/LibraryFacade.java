package net.focik.homeoffice.library.domain;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.audit.AuditAction;
import net.focik.homeoffice.audit.AuditLog;
import net.focik.homeoffice.library.domain.exception.BookAlreadyExistException;
import net.focik.homeoffice.library.domain.exception.BookNotFoundException;
import net.focik.homeoffice.library.domain.exception.BookstoreNotFoundException;
import net.focik.homeoffice.library.domain.exception.SeriesNotFoundException;
import net.focik.homeoffice.library.domain.model.*;
import net.focik.homeoffice.library.domain.port.primary.*;
import net.focik.homeoffice.userservice.domain.AppUser;
import net.focik.homeoffice.userservice.domain.UserFacade;
import org.springframework.data.domain.Page;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Component
@RequiredArgsConstructor
public class LibraryFacade implements FindBookUseCase, SaveBookUseCase, DeleteBookUseCase, SaveUserBookUseCase,
        FindSeriesUseCase, FindUserBookUseCase, FindBookstoreUseCase, SaveBookstoreUseCase, DeleteBookstoreUseCase,
        DeleteUserBookUseCase, FindAuthorUseCase, FindCategoryUseCase, SaveAuthorUseCase, SaveCategoryUseCase, SaveSeriesUseCase, DeleteAuthorUseCase, DeleteSeriesUseCase,FindAudiobookAvailabilityUseCase {

    private final UserFacade userFacade;
    private final BookService bookService;
    private final BookScraperService scraperService;
    private final SeriesService seriesService;
    private final UserBookService userBookService;
    private final BookstoreService bookstoreService;
    private final AuthorService authorService;
    private final CategoryService categoryService;
    private final AudiobookAvailabilityService audiobookAvailabilityService;
    private final SeriesNewVolumesService seriesNewVolumesService;

    @Override
    public Book findBook(Integer idBook) {
        return bookService.findBook(idBook);
    }

    @Override
    public List<Book> findAllBooks() {
        return bookService.findAllBooks();
    }

    @Override
    public Page<Book> findBooksPageable(int page, int size, String sortField, String sortDirection) {
        return bookService.findBooksPageable(page, size, sortField, sortDirection);
    }

    @Override
    public List<Book> findAllBooksInSeries(Integer idSeries) {
        Series series = seriesService.findSeries(idSeries);
        return bookService.findAllBooksInSeries(series);
    }

    @Override
    public Book findBookByUrl(String url) {
        return scraperService.findBookByUrl(url);
    }

    @Override
    public List<Book> findNewBooksInSeriesByUrl(Integer idSeries, String urlSeries) {
        return checkSeriesSource(seriesService.findSeries(idSeries), urlSeries).stream()
                .map(ScrapedVolume::book)
                .toList();
    }

    @Override
    public List<SeriesNewVolume> checkNewVolumes(Integer idSeries, String url) {
        Series series = seriesService.findSeries(idSeries);
        List<String> urls = url != null && !url.isBlank() ? List.of(url.trim()) : supportedSeriesUrls(series);
        for (String sourceUrl : urls) {
            checkSeriesSource(series, sourceUrl);
        }
        return seriesNewVolumesService.findVisible(idSeries);
    }

    @Override
    public List<SeriesNewVolume> findNewVolumes(Integer idSeries) {
        return seriesNewVolumesService.findVisible(idSeries);
    }

    @Override
    public void dismissNewVolume(Integer idSeries, Long volumeId) {
        if (seriesNewVolumesService.dismiss(idSeries, volumeId)) {
            refreshNewBooksFlag(idSeries);
        }
    }

    /**
     * Jedno źródło cyklu: tomy spoza katalogu trafiają do {@code library_series_new_volumes} (wyniki źródeł
     * się sumują), znacznik „nowe” = czy zostały nieukryte tomy, data sprawdzenia = teraz.
     */
    private List<ScrapedVolume> checkSeriesSource(Series series, String urlSeries) {
        log.debug("Trying to find new books in series {} with URL: {}", series.getTitle(), urlSeries);
        List<String> existingTitles = bookService.findAllBooksInSeries(series).stream()
                .map(Book::getTitle)
                .toList();
        List<ScrapedVolume> found = scraperService.findVolumesInSeries(urlSeries, existingTitles);
        log.debug("Found new books in series with titles {}",
                found.stream().map(volume -> volume.book().getTitle()).collect(Collectors.joining(";")));
        seriesNewVolumesService.replaceForSource(series.getId(), urlSeries, found);

        Series fresh = seriesService.findSeries(series.getId());
        fresh.setCheckDate(LocalDateTime.now());
        fresh.setHasNewBooks(seriesNewVolumesService.hasVisible(series.getId()));
        seriesService.saveSeries(fresh);
        return found;
    }

    /** Adresy cyklu ({@code ;;}), z których umiemy czytać tomy bez AI: lubimyczytac, legimi, upolujebooka. */
    static List<String> supportedSeriesUrls(Series series) {
        List<String> supportedHosts = List.of(WebSite.LUBIMY_CZYTAC.getUrl(), WebSite.LEGIMI.getUrl(),
                WebSite.UPOLUJ_EBOOKA.getUrl());
        return Arrays.stream(Optional.ofNullable(series.getUrl()).orElse("").split(";;"))
                .map(String::trim)
                .filter(url -> !url.isEmpty())
                .filter(url -> supportedHosts.stream().anyMatch(url::contains))
                .distinct()
                .toList();
    }

    /** Znacznik „nowe” cyklu zgodny z zapamiętanymi tomami (zapis tylko przy zmianie). */
    private void refreshNewBooksFlag(Integer idSeries) {
        Series series = seriesService.findSeries(idSeries);
        boolean hasNew = seriesNewVolumesService.hasVisible(idSeries);
        if (!Objects.equals(series.getHasNewBooks(), hasNew)) {
            series.setHasNewBooks(hasNew);
            seriesService.saveSeries(series);
        }
    }

    /** Książka w katalogu = jej tom przestaje być „nowy” (cykl o id 2 to pusty wpis „bez cyklu”). */
    private void onBookSavedInCatalog(Book book) {
        if (book == null || book.getSeries() == null || book.getSeries().getId() == null
                || book.getSeries().getId() == 2) {
            return;
        }
        if (seriesNewVolumesService.removeMatching(book.getSeries().getId(), book.getTitle())) {
            refreshNewBooksFlag(book.getSeries().getId());
        }
    }

    @Override
    public Page<Book> findBooksPageableWithFilters(int page, int size, String sortField, String sortDirection, String globalFilter, String title, String author, String category, String series) {
        return bookService.findBooksPageableWithFilters(page, size, sortField, sortDirection, globalFilter, title, author, category, series);
    }

    @Override
    public List<Book> findAllBooksByAuthor(int id) {
        return bookService.findAllBooksByAuthor(id);
    }

    @Override
    @AuditLog(action = AuditAction.CREATE, entityType = "Book")
    public Book addBook(Book book) {
        book.setCategories(categoryService.validCategories(book.getCategories()));
        book.setAuthors(authorService.validAuthors(book.getAuthors()));
        if (Objects.nonNull(book.getSeries())) {
            book.setSeries(seriesService.validSeries(book.getSeries()));
        }
        Book saved = bookService.addBook(book);
        onBookSavedInCatalog(saved);
        return saved;
    }

    @Override
    @AuditLog(action = AuditAction.DELETE, entityType = "Book")
    public void deleteBook(Integer idBook) {
        bookService.deleteBook(idBook);
    }

    @Override
    @AuditLog(action = AuditAction.UPDATE, entityType = "Book")
    public Book updateBook(Book book) {
        Book saved = bookService.updateBook(book);
        onBookSavedInCatalog(saved);
        return saved;
    }

    @Override
    public Series findSeries(Integer idSeries) {
        return seriesService.findSeries(idSeries);
    }

    @Override
    public Series findSeriesByTitle(String name) {
        return seriesService.findSeriesByTitle(name);
    }

    @Override
    public List<Series> getAllSeries() {
        return seriesService.getAllSeries();
    }

    @Override
    public List<UserBook> findUserBooksForBookId(Integer idBook, String userName) {
        AppUser user = userFacade.findUserByUsername(userName);
        return userBookService.findUserBooksForBookId(idBook, Math.toIntExact(user.getId()));
    }

    @Override
    public Map<Integer, BookstoreUsage> findBookstoreUsage(String userName) {
        AppUser user = userFacade.findUserByUsername(userName);
        return userBookService.findBookstoreUsage(user.getId());
    }

    @Override
    public Map<Integer, AuthorProgress> findAuthorProgress(String userName) {
        AppUser user = userFacade.findUserByUsername(userName);
        Map<Integer, Map<ReadingStatus, Long>> userCounts = userBookService.countBooksByAuthorAndStatus(user.getId());
        Map<Integer, AuthorProgress> result = new java.util.HashMap<>();
        bookService.countBooksByAuthor().forEach((authorId, bookCount) -> {
            Map<ReadingStatus, Long> counts = userCounts.getOrDefault(authorId, Map.of());
            result.put(authorId, new AuthorProgress(bookCount,
                    Math.min(bookCount, counts.getOrDefault(ReadingStatus.READ, 0L)),
                    counts.getOrDefault(ReadingStatus.READ_NOW, 0L)));
        });
        return result;
    }

    @Override
    public Map<Integer, SeriesProgress> findSeriesProgress(String userName) {
        AppUser user = userFacade.findUserByUsername(userName);
        Map<Integer, Map<ReadingStatus, Long>> userCounts = userBookService.countBooksBySeriesAndStatus(user.getId());
        Map<Integer, SeriesProgress> result = new java.util.HashMap<>();
        bookService.countBooksBySeries().forEach((seriesId, bookCount) -> {
            Map<ReadingStatus, Long> counts = userCounts.getOrDefault(seriesId, Map.of());
            result.put(seriesId, new SeriesProgress(bookCount,
                    Math.min(bookCount, counts.getOrDefault(ReadingStatus.READ, 0L)),
                    counts.getOrDefault(ReadingStatus.READ_NOW, 0L)));
        });
        return result;
    }

    @Override
    public Map<Integer, ReadingStatus> findShelfStatusesForBooks(String userName, Collection<Integer> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return Map.of();
        }
        AppUser user = userFacade.findUserByUsername(userName);
        return userBookService.findShelfStatuses(user.getId(), bookIds);
    }

    @Override
    public List<UserBook> findUserBooksByUser(String userName) {
        AppUser user = userFacade.findUserByUsername(userName);
        return userBookService.findUserBookByUser(user.getId());
    }

    @Override
    public UserBook findUserBook(Integer idUserBook) {
        return userBookService.findUserBook(idUserBook);
    }

    @Override
    public List<UserBook> findBookByUserAndReadStatus(String userName, ReadingStatus readingStatus) {
        AppUser user = userFacade.findUserByUsername(userName);
        return userBookService.findBookByUserAndReadStatus(user.getId(), readingStatus);
    }

    @Override
    public List<UserBook> findBookByUserAndReadStatusAndYear(String userName, ReadingStatus readingStatus, int year) {
        AppUser user = userFacade.findUserByUsername(userName);
        return userBookService.findBookByUserAndReadStatusAndYear(user.getId(), readingStatus, year);
    }

    @Override
    public List<UserBook> findUserBooksByQuery(String userName, String query) {
        AppUser user = userFacade.findUserByUsername(userName);
        return userBookService.findUserBooksByQuery(user.getId(), query);
    }

    @Override
    public List<UserBook> findUserBooksByBookstore(String userName, Integer idBookstore) {
        AppUser user = userFacade.findUserByUsername(userName);
        return userBookService.findUserBooksByBookstore(user.getId(), idBookstore);
    }

    @Override
    public List<UserBook> findUserBooksInSeries(String userName, Integer idSeries) {
        AppUser user = userFacade.findUserByUsername(userName);
        Series series = seriesService.findSeries(idSeries);
        return userBookService.findUserBooksInSeries(user.getId(), series);
    }

    @Override
    public List<Bookstore> findAllBookstores() {
        return bookstoreService.findAllBookstores();
    }

    @Override
    public List<BookStatisticDto> getStatistics(String userName) {
        AppUser user = userFacade.findUserByUsername(userName);
        return userBookService.getStatistics(user.getId());
    }

    @Override
    public Map<Bookstore, Long> getStatisticsBookstore(String userName) {
        AppUser user = userFacade.findUserByUsername(userName);
        List<Bookstore> allBookstores = bookstoreService.findAllBookstores();
        return userBookService.getStatisticsBookstore(user.getId(), allBookstores);
    }

    @Override
    public Bookstore findBookstoreById(Integer id) {
        return bookstoreService.findBookstore(id);
    }

    @Override
    @AuditLog(action = AuditAction.CREATE, entityType = "Bookstore")
    public Bookstore addBookstore(Bookstore bookstore) {
        return bookstoreService.addBookstore(bookstore);
    }

    @Override
    @AuditLog(action = AuditAction.UPDATE, entityType = "Bookstore")
    public Bookstore updateBookstore(Bookstore bookstore) {
        return bookstoreService.updateBookstore(bookstore);
    }

    @Override
    @AuditLog(action = AuditAction.DELETE, entityType = "Bookstore")
    public void deleteBookstore(Integer idBookstore) {
        // BookstoreService odrzuca księgarnię z pozycjami na półce (BookstoreCanNotBeDeletedException → 4xx
        // z komunikatem); wcześniej fasada rzucała tu IllegalStateException, które kończyło się błędem 500.
        bookstoreService.deleteBookstore(idBookstore);
    }

    @Override
    @AuditLog(action = AuditAction.CREATE, entityType = "UserBook")
    public UserBook addUserBook(UserBook userBook, String userName) {
        AppUser user = userFacade.findUserByUsername(userName);
        userBook.setUser(user);
        return userBookService.addUserBook(userBook);
    }

    @Override
    @AuditLog(action = AuditAction.UPDATE, entityType = "UserBook")
    public UserBook updateUserBook(UserBook userBook) {
        // Znacznik „nowe” cyklu dotyczy tomów spoza katalogu - czytanie go nie zmienia (wcześniej je gasiło).
        return userBookService.updateUserBook(userBook);
    }

    @Override
    @AuditLog(action = AuditAction.DELETE, entityType = "UserBook")
    public void deleteUserBook(Integer idUseBook) {
        userBookService.deleteUserBook(idUseBook);
    }

    @Override
    public Author getAuthor(Integer idAuthor) {
        return null;
    }

    @Override
    public List<Author> getAllAuthors() {
        return authorService.findAllAuthors();
    }

    @Override
    public Author findAuthorsByFirstAndLastName(String firstName, String lastName) {
        return authorService.findAuthorsByFirstAndLastName(firstName, lastName);
    }

    @Override
    public Map<Author, Long> getStatistics() {
        List<Author> allAuthors = authorService.findAllAuthors();
        return bookService.getStatistics(allAuthors);
    }

    @Override
    public Page<Author> findAuthorsAuthorsPageableWithFilters(int page, int size, String sortField, String sortDirection, String globalFilter) {
        return authorService.findAuthorsAuthorsPageableWithFilters(page, size, sortField, sortDirection, globalFilter);
    }

    @Override
    public Category getById(Integer idCategory) {
        return null;
    }

    @Override
    public Category getByName(String name) {
        return categoryService.findCategoryByName(name);
    }

    @Override
    public List<Category> getFromString(String categories) {
        return categoryService.getFromString(categories);
    }

    @Override
    public List<Category> getAll() {
        return categoryService.findAllCategories();
    }

    @Override
    @AuditLog(action = AuditAction.CREATE, entityType = "Author")
    public Author add(Author author) {
        return authorService.addAuthor(author);
    }

    @Override
    @AuditLog(action = AuditAction.UPDATE, entityType = "Author")
    public Author updateAuthor(Author author) {
        return authorService.updateAuthor(author);
    }

    @Override
    @AuditLog(action = AuditAction.CREATE, entityType = "Category")
    public Category add(Category category) {
        return categoryService.addCategory(category);
    }

    /**
     * Co tydzień sprawdza wszystkie cykle (także te ze znacznikiem „nowe” - mogły wyjść kolejne tomy), tylko
     * obsługiwane źródła (bez AI). Cykle startują co 3 minuty, żeby nie zasypać serwisów żądaniami.
     */
    @Scheduled(cron = "${scheduler.cron}") // Uruchamia metodę co piątek o 8 rano
    public void findNewBooksInSeriesScheduler() {
        log.info("Scheduled book finder started on {}", LocalDateTime.now());
        List<Series> seriesToProcess = seriesService.getAllSeries().stream()
                .filter(series -> !supportedSeriesUrls(series).isEmpty())
                .toList();

        log.info("Series to process: {}", seriesToProcess.size());
        try (ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor()) {
            for (int i = 0; i < seriesToProcess.size(); i++) {
                Series series = seriesToProcess.get(i);
                scheduler.schedule(() -> scheduleUrlsProcessing(series), i * 3L, TimeUnit.MINUTES);
            }
        } catch (Exception e) {
            log.error(e.getMessage());
        }
    }

    private void scheduleUrlsProcessing(Series series) {
        for (final String url : supportedSeriesUrls(series)) {
            try {
                log.info("SCHEDULE Processing url: {}", url);
                checkSeriesSource(series, url);
            } catch (Exception e) {
                log.error("SCHEDULE series {} url {} failed: {}", series.getId(), url, e.getMessage());
            }
        }
    }

    @Override
    @AuditLog(action = AuditAction.CREATE, entityType = "Series")
    public Series addSeries(Series series) {
        return seriesService.addSeries(series);
    }

    @Override
    @AuditLog(action = AuditAction.UPDATE, entityType = "Series")
    public Series updateSeries(Series series) {
        // Datę sprawdzenia i znacznik „nowe” ustawia tylko sprawdzanie źródeł - formularz nadpisałby je starym stanem.
        Series stored = seriesService.findSeries(series.getId());
        series.setCheckDate(stored.getCheckDate());
        series.setHasNewBooks(stored.getHasNewBooks());
        return seriesService.updateSeries(series);
    }

    @Override
    @AuditLog(action = AuditAction.DELETE, entityType = "Author")
    public void deleteAuthor(Integer idAuthor) {
        // AuthorService sam odrzuca autora z książkami (AuthorCanNotBeDeletedException). Wcześniej fasada rzucała
        // wyjątek także po udanym usunięciu, więc każde usunięcie kończyło się komunikatem o błędzie.
        authorService.deleteAuthor(idAuthor);
    }

    @Override
    @AuditLog(action = AuditAction.DELETE, entityType = "Series")
    public void deleteSeries(Integer idSeries) {
        Series series = Optional.ofNullable(seriesService.findSeries(idSeries)).orElseThrow(() -> new SeriesNotFoundException(idSeries));
        List<Book> booksInSeries = bookService.findAllBooksInSeries(series);
        if (!booksInSeries.isEmpty()) {
            throw new IllegalStateException("Nie można usunąć serii '" + series.getTitle() +
                    "', ponieważ zawiera " + booksInSeries.size() + " książek. " +
                    "Najpierw usuń lub przenieś książki z tej serii.");
        }
        seriesService.deleteSeries(idSeries);
        seriesNewVolumesService.deleteAllForSeries(idSeries);
    }

    @Override
    public AudiobookAvailability checkAvailability(Integer bookId) {
        Book book = findBook(bookId);
        if (Objects.isNull(book)) {
            throw new BookNotFoundException(bookId);
        }
        List<Bookstore> allBookstores = findAllBookstores();
        return audiobookAvailabilityService.checkAvailability(book, allBookstores);
    }
}