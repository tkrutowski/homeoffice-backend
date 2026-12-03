package net.focik.homeoffice.library.api;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.library.api.dto.AudiobookAvailabilityResponseDto;
import net.focik.homeoffice.library.api.dto.BookApiDto;
import net.focik.homeoffice.library.api.dto.BookSearchResultDto;
import net.focik.homeoffice.library.api.dto.BookTextSearchRequestDto;
import net.focik.homeoffice.library.api.dto.BookTextSearchResponseDto;
import net.focik.homeoffice.library.api.mapper.ApiBookMapper;
import net.focik.homeoffice.library.api.mapper.ApiBookSearchResultMapper;
import net.focik.homeoffice.library.api.mapper.AudiobookAvailabilityMapper;
import net.focik.homeoffice.library.domain.model.Book;
import net.focik.homeoffice.library.domain.port.primary.DeleteBookUseCase;
import net.focik.homeoffice.library.domain.port.primary.FindAudiobookAvailabilityUseCase;
import net.focik.homeoffice.library.domain.model.ReadingStatus;
import net.focik.homeoffice.library.domain.port.primary.FindBookUseCase;
import net.focik.homeoffice.library.domain.port.primary.FindUserBookUseCase;
import net.focik.homeoffice.library.domain.port.primary.SaveBookUseCase;
import net.focik.homeoffice.library.domain.port.primary.SearchBookUseCase;
import net.focik.homeoffice.utils.UserHelper;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Slf4j
@AllArgsConstructor
@RestController
@RequestMapping("/api/v1/library/book")
public class BookController {

    private final SaveBookUseCase saveBookUseCase;
    private final FindBookUseCase findBookUseCase;
    private final FindUserBookUseCase findUserBookUseCase;
    private final DeleteBookUseCase deleteBookUseCase;
    private final ModelMapper mapper;
    private final ApiBookMapper bookMapper;
    private final FindAudiobookAvailabilityUseCase findAudiobookAvailabilityUseCase;
    private final AudiobookAvailabilityMapper audiobookAvailabilityMapper;
    private final SearchBookUseCase searchBookUseCase;
    private final ApiBookSearchResultMapper bookSearchResultMapper;

    @GetMapping("/search")
    @PreAuthorize("hasAnyAuthority('LIBRARY_READ_ALL','LIBRARY_READ') or hasRole('ROLE_ADMIN')")
    ResponseEntity<List<BookSearchResultDto>> searchBooks(@RequestParam(name = "title") String title,
                                                          @RequestParam(name = "author", defaultValue = "") String author) {
        log.info("Request to search books: title='{}', author='{}'", title, author);
        if (title.isBlank()) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
        List<BookSearchResultDto> results = searchBookUseCase.searchBooks(title, author).stream()
                .map(bookSearchResultMapper::toDto)
                .toList();
        log.info("Book search found {} candidates", results.size());
        return new ResponseEntity<>(results, HttpStatus.OK);
    }

    /** Każde wywołanie to jedno zapytanie do modelu AI, stąd limit długości tekstu. */
    private static final int MAX_SEARCH_TEXT_LENGTH = 500;

    @PostMapping("/search/text")
    @PreAuthorize("hasAnyAuthority('LIBRARY_READ_ALL','LIBRARY_READ') or hasRole('ROLE_ADMIN')")
    ResponseEntity<BookTextSearchResponseDto> searchBooksByText(@RequestBody BookTextSearchRequestDto request) {
        String text = request == null || request.text() == null ? "" : request.text().trim();
        log.info("Request to search books by text: '{}'", text);
        if (text.isEmpty() || text.length() > MAX_SEARCH_TEXT_LENGTH) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
        BookTextSearchResponseDto response = bookSearchResultMapper.toDto(
                searchBookUseCase.searchBooksByText(text, UserHelper.getUserName()));
        log.info("Text search understood as {} ({}), found {} candidates, series answer: {}", response.query(),
                response.intent(), response.candidates().size(), response.series() == null ? null : response.series().status());
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    /** Limit API Claude dla jednego obrazu; frontend i tak powinien zmniejszać zdjęcie przed wysłaniem. */
    static final int MAX_SEARCH_IMAGE_BYTES = 5 * 1024 * 1024;

    /**
     * Wyszukiwanie po zdjęciu okładki (multipart, pole {@code image}). Odpowiedź ma ten sam kształt co
     * {@code /search/text} (zawsze intencja {@code FIND_BOOK}). Każde wywołanie to jedno zapytanie do modelu AI.
     */
    @PostMapping(value = "/search/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('LIBRARY_READ_ALL','LIBRARY_READ') or hasRole('ROLE_ADMIN')")
    ResponseEntity<BookTextSearchResponseDto> searchBooksByImage(@RequestParam("image") MultipartFile image) throws IOException {
        log.info("Request to search books by image: {} bytes, declared type {}", image.getSize(), image.getContentType());
        if (image.isEmpty()) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
        if (image.getSize() > MAX_SEARCH_IMAGE_BYTES) {
            return new ResponseEntity<>(HttpStatus.CONTENT_TOO_LARGE);
        }
        byte[] bytes = image.getBytes();
        // typ z nagłówka bywa pusty/błędny (np. HEIC z iPhone'a) - liczy się zawartość pliku
        String mimeType = detectImageType(bytes);
        if (mimeType == null) {
            log.info("Rejected search image: unsupported format (declared {})", image.getContentType());
            return new ResponseEntity<>(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        }
        BookTextSearchResponseDto response = bookSearchResultMapper.toDto(
                searchBookUseCase.searchBooksByImage(bytes, mimeType));
        log.info("Image search understood as {}, found {} candidates", response.query(), response.candidates().size());
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    /** Rozpoznaje formaty obsługiwane przez Claude po sygnaturze pliku; inne (HEIC, BMP...) dają null. */
    static String detectImageType(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return "image/png";
        }
        if (b.length >= 6 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8'
                && (b[4] == '7' || b[4] == '9') && b[5] == 'a') {
            return "image/gif";
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('LIBRARY_READ_ALL','LIBRARY_READ') or hasRole('ROLE_ADMIN')")
    ResponseEntity<BookApiDto> getById(@PathVariable int id) {
        log.info("Request to get book by id: {}", id);
        Book book = findBookUseCase.findBook(id);
        if (book == null) {
            log.warn("No book found with id: {}", id);
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }

        log.info("Book found: {}", book);
        return new ResponseEntity<>(bookMapper.toDto(book), HttpStatus.OK);
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('LIBRARY_READ_ALL','LIBRARY_READ') or hasRole('ROLE_ADMIN')")
    ResponseEntity<List<BookApiDto>> getAllBooks() {
        log.info("Request to get all books");
        List<Book> allBooks = findBookUseCase.findAllBooks();
        log.info("Found {} books", allBooks.size());
        return new ResponseEntity<>(allBooks.stream()
                .peek(book -> log.debug("Found book {}", book))
                .map(bookMapper::toDto)
                .peek(dto -> log.debug("Mapped found book {}", dto))
                .toList(), HttpStatus.OK);
    }

    @GetMapping("/url")
    @PreAuthorize("hasAnyAuthority('LIBRARY_READ_ALL','LIBRARY_READ') or hasRole('ROLE_ADMIN')")
    ResponseEntity<BookApiDto> getBookByUrl(@RequestParam(name = "url") String url) {
        log.info("Request to get book by URL: {}", url);
        Book bookDtoByUrl = findBookUseCase.findBookByUrl(url);
        if (bookDtoByUrl == null) {
            log.warn("No book found with URL: {}", url);
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
        BookApiDto dto = bookMapper.toDto(bookDtoByUrl);
        log.info("Book found: {}", dto);
        return new ResponseEntity<>(dto, HttpStatus.OK);
    }

    @PreAuthorize("hasAnyAuthority('LIBRARY_READ_ALL','LIBRARY_READ') or hasRole('ROLE_ADMIN')")
    @GetMapping("/page")
    ResponseEntity<Page<BookApiDto>> getBooksPage(
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            @RequestParam(name = "sort", defaultValue = "") String sortField,
            @RequestParam(name = "direction", defaultValue = "ASC") String sortDirection,
                @RequestParam(name = "globalFilter", required = false) String globalFilter,
            @RequestParam(name = "title", required = false) String title,
            @RequestParam(name = "author", required = false) String author,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "series", required = false) String series
    ) {
       log.info("Request to get books page with page: {}, size: {}, sort: {}, direction: {}, globalFilter: {}, title: {}, author: {}, category: {}, series: {}", page, size, sortField, sortDirection, globalFilter, title, author, category, series);
        Page<Book> booksPage = findBookUseCase.findBooksPageableWithFilters(page, size, sortField, sortDirection, globalFilter, title, author, category, series);

        Page<BookApiDto> dtoPage = booksPage.map(bookMapper::toDto);
        fillShelfStatuses(dtoPage.getContent());

        log.debug("Found {} books on page {} of {}",
                dtoPage.getNumberOfElements(),
                dtoPage.getNumber(),
                dtoPage.getTotalPages());

        return ResponseEntity.ok(dtoPage);
    }

    /** Jedno zapytanie o statusy na półce dla całej strony (zamiast {@code /userbook/check} per książka). */
    private void fillShelfStatuses(List<BookApiDto> books) {
        List<Integer> bookIds = books.stream()
                .filter(Objects::nonNull)
                .map(BookApiDto::getId)
                .filter(Objects::nonNull)
                .toList();
        if (bookIds.isEmpty()) {
            return;
        }
        Map<Integer, ReadingStatus> statuses = findUserBookUseCase.findShelfStatusesForBooks(UserHelper.getUserName(), bookIds);
        books.stream()
                .filter(Objects::nonNull)
                .forEach(book -> book.setShelfStatus(statuses.get(book.getId())));
    }

    @GetMapping("/series/{id}")
    @PreAuthorize("hasAnyAuthority('LIBRARY_READ_ALL','LIBRARY_READ') or hasRole('ROLE_ADMIN')")
    ResponseEntity<List<BookApiDto>> getAllBooksInSeries(@PathVariable int id) {
        log.info("Request to get all books in series with id: {}", id);
        List<BookApiDto> existedBooks = findBookUseCase.findAllBooksInSeries(id).stream()
                .peek(book -> log.debug("Found book {}", book))
                .map(bookMapper::toDto)
                .peek(dto -> log.debug("Mapped found book {}", dto))
                .toList();
        log.info("Found {} books in series with id: {}", existedBooks.size(), id);
        fillShelfStatuses(existedBooks);
        return new ResponseEntity<>(existedBooks.stream()
                .sorted(Comparator.comparing(BookApiDto::getBookInSeriesNo))
                .collect(Collectors.toList()), HttpStatus.OK);
    }

    @GetMapping("/author/{id}")
    @PreAuthorize("hasAnyAuthority('LIBRARY_READ_ALL','LIBRARY_READ') or hasRole('ROLE_ADMIN')")
    ResponseEntity<List<BookApiDto>> getAllBooksByAuthor(@PathVariable int id) {
        log.info("Request to get all books by author with id: {}",id);
        List<BookApiDto> existedBooks = findBookUseCase.findAllBooksByAuthor(id).stream()
                .peek(book -> log.debug("Found book {}", book))
                .map(bookMapper::toDto)
                .peek(dto -> log.debug("Mapped found book {}", dto))
                .toList();
        log.info("Found {} books by author with id: {}", existedBooks.size(), id);
        fillShelfStatuses(existedBooks);
        return new ResponseEntity<>(existedBooks, HttpStatus.OK);
    }

    @GetMapping("/series/new/{id}")
    @PreAuthorize("hasAnyAuthority('LIBRARY_READ_ALL','LIBRARY_READ') or hasRole('ROLE_ADMIN')")
    ResponseEntity<List<BookApiDto>> getNewBooksInSeries(@PathVariable int id, @RequestParam(name = "url") String url) {
        log.info("Request to get new books in series with id: {} and URL: {}", id, url);
        List<BookApiDto> newBooks = findBookUseCase.findNewBooksInSeriesByUrl(id, url).stream()
                .peek(book -> log.debug("Found book {}", book))
                .map(bookDto -> mapper.map(bookDto, BookApiDto.class))
                .peek(dto -> log.debug("Mapped found book {}", dto))
                .toList();

        log.info("Found {} new books in series with id: {} using URL: {}", newBooks.size(), id, url);

        return new ResponseEntity<>(newBooks.stream()
                .sorted(Comparator.comparing(BookApiDto::getBookInSeriesNo))
                .collect(Collectors.toList()), HttpStatus.OK);
    }

    @GetMapping("/{bookId}/audiobook-availability")
    public ResponseEntity<AudiobookAvailabilityResponseDto> getAudiobookAvailability(@PathVariable Integer bookId) {
        var availability = findAudiobookAvailabilityUseCase.checkAvailability(bookId);
        return ResponseEntity.ok(audiobookAvailabilityMapper.toResponseDto(availability));
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('LIBRARY_WRITE_ALL','LIBRARY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<BookApiDto> addBook(@RequestBody BookApiDto bookDto) {
        log.info("Request to add a new book received with data: {}", bookDto);

        Book bookToAdd = bookMapper.toDomain(bookDto);
        log.debug("Mapped Book DTO to domain object: {}", bookToAdd);

        Book bookAdded = saveBookUseCase.addBook(bookToAdd);
        log.info("Book added successfully: {}", bookAdded);

        BookApiDto dto = bookMapper.toDto(bookAdded);
        log.debug("Mapped added book to DTO: {}", dto);
        return new ResponseEntity<>(dto, HttpStatus.CREATED);
    }

    @PutMapping()
    @PreAuthorize("hasAnyAuthority('LIBRARY_WRITE_ALL','LIBRARY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<BookApiDto> editBook(@RequestBody BookApiDto bookDto) {
        log.info("Request to edit a book received with data: {}", bookDto);

        Book bookToUpdate = bookMapper.toDomain(bookDto);
        log.debug("Mapped Book DTO to domain object: {}", bookToUpdate);

        Book updatedBook = saveBookUseCase.updateBook(bookToUpdate);
        log.info("Book updated successfully: {}", updatedBook);

        BookApiDto dto = bookMapper.toDto(updatedBook);
        log.debug("Mapped added book to DTO: {}", dto);
        return new ResponseEntity<>(dto, HttpStatus.OK);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('LIBRARY_DELETE_ALL','LIBRARY_DELETE') or hasRole('ROLE_ADMIN')")
    public void deleteBook(@PathVariable Integer id) {
        log.info("Request to delete book with id: {}", id);
        deleteBookUseCase.deleteBook(id);
        log.info("Book with id: {} deleted successfully", id);
    }
}