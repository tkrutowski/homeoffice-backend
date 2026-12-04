package net.focik.homeoffice.library.domain.port.secondary;

import net.focik.homeoffice.library.domain.model.EditionType;
import net.focik.homeoffice.library.domain.model.ReadingStatus;
import net.focik.homeoffice.library.domain.model.UserBook;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public interface UserBookRepository {

    UserBook add(UserBook userBook);

    UserBook edit(UserBook userBook);

    boolean delete(Integer id);

    List<UserBook> findAllByIdBook(Integer idBook);

    List<UserBook> findAllByUserAndReadStatus(Long idUser, ReadingStatus readingStatus);

    List<UserBook> findAllByUser(Long idUser);

    List<UserBook> findAllByUserAndTitle(Long idUser, String title);

    List<UserBook> findAllByUserAndSeries(Long idUser, String title);

    List<UserBook> findAllByBookstore(Integer idBookstore);

    List<UserBook> findAllByUserAndBookstore(Long idUser, Integer idBookstore);

    List<UserBook> findAllByUserAndReadStatusAndYear(Long idUser, ReadingStatus readingStatus, LocalDate startDate, LocalDate stopDate);

    List<UserBook> findAllByUserAndAuthor(Long id, String query);

    List<Integer> findDistinctReadToYearsByUserId(Long id);

    Long countBooksByUserIdAndYearAndEditionType(Long id, Integer year, EditionType editionType);

    Long countReadBooksByUserIdAndBookstoreId(Long id, Integer bookstoreId);

    Optional<UserBook> findById(Integer id);

    /** Statusy pozycji użytkownika dla podanych książek: id książki → statusy wszystkich jej pozycji (książek bez pozycji brak w mapie). */
    Map<Integer, List<ReadingStatus>> findReadingStatusesByUserAndBooks(Long idUser, Collection<Integer> bookIds);

    /** Id księgarni → status → liczba pozycji użytkownika z tej księgarni w tym statusie. */
    Map<Integer, Map<ReadingStatus, Long>> countByBookstoreAndStatus(Long idUser);

    /** Id autora → status → liczba różnych książek użytkownika tego autora w tym statusie. */
    Map<Integer, Map<ReadingStatus, Long>> countBooksByAuthorAndStatus(Long idUser);

    /** Id cyklu → status → liczba różnych książek użytkownika z tego cyklu w tym statusie. */
    Map<Integer, Map<ReadingStatus, Long>> countBooksBySeriesAndStatus(Long idUser);

}
