package net.focik.homeoffice.library.infrastructure.jpa;

import net.focik.homeoffice.library.domain.model.EditionType;
import net.focik.homeoffice.library.domain.model.ReadingStatus;
import net.focik.homeoffice.library.infrastructure.dto.UserBookDbDto;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

interface UserBookDtoRepository extends CrudRepository<UserBookDbDto, Integer> {
    List<UserBookDbDto> findAllByBook_Id(Integer idBook);

    List<UserBookDbDto> findAllByUser_Id(Long idUser);

    List<UserBookDbDto> findAllByReadingStatusAndUser_Id(ReadingStatus readingStatus, Long idUser);

    @Query("SELECT COUNT(ub) FROM UserBookDbDto ub WHERE " +
            "ub.user.id = :userId AND " +
            "ub.editionType = :editionType AND " +
            "ub.readingStatus = 'READ' AND " +
            "YEAR(ub.readTo) = :year")
    Long countBooksByUserIdAndYearAndEditionType(Long userId, Integer year, EditionType editionType);

    List<UserBookDbDto> findAllByReadingStatusAndUser_IdAndReadToBetween(ReadingStatus readingStatus, Long idUser, LocalDate startDate, LocalDate endDate);


    List<UserBookDbDto> findAllByUser_IdAndBook_TitleContainingIgnoreCase(Long userId, String title);

    List<UserBookDbDto> findAllByUser_IdAndBook_Series_TitleContainingIgnoreCase(Long userId, String seriesTitle);

    List<UserBookDbDto> findAllByBookstore_Id(Integer idBookstore);

    List<UserBookDbDto> findAllByUser_IdAndBookstore_Id(Long idUser, Integer idBookstore);

    /** Same pary (id książki, status) - bez ładowania encji książek; do znacznika „na półce” na liście katalogu. */
    @Query("SELECT ub.book.id AS bookId, ub.readingStatus AS readingStatus FROM UserBookDbDto ub " +
            "WHERE ub.user.id = :userId AND ub.book.id IN :bookIds")
    List<BookReadingStatusView> findReadingStatusesByUserIdAndBookIds(Long userId, Collection<Integer> bookIds);

    /** Książki użytkownika (bez powtórzeń) w cyklach wg statusu: [id cyklu, status, liczba książek]. */
    @Query("SELECT ub.book.series.id, ub.readingStatus, COUNT(DISTINCT ub.book.id) FROM UserBookDbDto ub " +
            "WHERE ub.user.id = :userId AND ub.book.series IS NOT NULL " +
            "GROUP BY ub.book.series.id, ub.readingStatus")
    List<Object[]> countBooksBySeriesAndStatus(Long userId);

    /** Książki użytkownika (bez powtórzeń) wg autora i statusu: [id autora, status, liczba książek]. */
    @Query("SELECT a.id, ub.readingStatus, COUNT(DISTINCT ub.book.id) FROM UserBookDbDto ub JOIN ub.book.authors a " +
            "WHERE ub.user.id = :userId GROUP BY a.id, ub.readingStatus")
    List<Object[]> countBooksByAuthorAndStatus(Long userId);

    /** Pozycje użytkownika wg księgarni i statusu: [id księgarni, status, liczba pozycji]. */
    @Query("SELECT ub.bookstore.id, ub.readingStatus, COUNT(ub) FROM UserBookDbDto ub " +
            "WHERE ub.user.id = :userId AND ub.bookstore IS NOT NULL GROUP BY ub.bookstore.id, ub.readingStatus")
    List<Object[]> countByBookstoreAndStatus(Long userId);

    interface BookReadingStatusView {
        Integer getBookId();

        ReadingStatus getReadingStatus();
    }

    @Query("SELECT DISTINCT ub FROM UserBookDbDto ub JOIN ub.book.authors a WHERE ub.user.id = :userId AND (LOWER(a.lastName) LIKE LOWER(CONCAT('%', :authorName, '%')) OR LOWER(a.firstName) LIKE LOWER(CONCAT('%', :authorName, '%')))")
    List<UserBookDbDto> findAllByUserIdAndAuthorName(Long userId, String authorName);

    @Query("SELECT DISTINCT YEAR(ub.readTo) FROM UserBookDbDto ub WHERE ub.user.id = :userId AND ub.readTo IS NOT NULL ORDER BY YEAR(ub.readTo) DESC")
    List<Integer> findDistinctReadToYearsByUserId(Long userId);

    @Query("SELECT COUNT(ub) FROM UserBookDbDto ub WHERE " +
            "ub.user.id = :userId AND " +
            "ub.bookstore.id = :bookstoreId AND " +
            "ub.readingStatus = 'READ'")
    Long countReadBooksByUserIdAndBookstoreId(Long userId, Integer bookstoreId);
}
