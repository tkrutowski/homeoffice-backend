package net.focik.homeoffice.library.domain.port.primary;

import net.focik.homeoffice.library.domain.model.BookStatisticDto;
import net.focik.homeoffice.library.domain.model.Bookstore;
import net.focik.homeoffice.library.domain.model.ReadingStatus;
import net.focik.homeoffice.library.domain.model.UserBook;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface FindUserBookUseCase {
    List<UserBook> findUserBooksForBookId(Integer idBook, String userName);

    /** Najważniejszy status na półce użytkownika dla każdej z książek (Czytam > Poczekalnia > Przeczytana); książek spoza półki brak w mapie. */
    Map<Integer, ReadingStatus> findShelfStatusesForBooks(String userName, Collection<Integer> bookIds);
    List<UserBook> findUserBooksByUser(String userName);

    UserBook findUserBook(Integer idUserBook);

    List<UserBook> findBookByUserAndReadStatus(String userName, ReadingStatus readingStatus);

    List<UserBook> findUserBooksByQuery(String userName, String query);

    /** Pozycje użytkownika z dokładnie tego cyklu (po id cyklu, nie po fragmencie nazwy). */
    List<UserBook> findUserBooksInSeries(String userName, Integer idSeries);

    /** Pozycje użytkownika kupione / wypożyczone w danej księgarni. */
    List<UserBook> findUserBooksByBookstore(String userName, Integer idBookstore);

    List<UserBook> findBookByUserAndReadStatusAndYear(String userName, ReadingStatus readingStatus, int year);

    List<BookStatisticDto> getStatistics(String userName);

    Map<Bookstore, Long> getStatisticsBookstore(String userName);
}
