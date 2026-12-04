package net.focik.homeoffice.library.domain.port.primary;

import net.focik.homeoffice.library.domain.model.Bookstore;
import net.focik.homeoffice.library.domain.model.BookstoreUsage;

import java.util.List;
import java.util.Map;

public interface FindBookstoreUseCase {

    List<Bookstore> findAllBookstores();
    Bookstore findBookstoreById(Integer id);

    /** Id księgarni → pozycje zalogowanego użytkownika (przeczytane / czekające); księgarnie bez pozycji pominięte. */
    Map<Integer, BookstoreUsage> findBookstoreUsage(String userName);

}
