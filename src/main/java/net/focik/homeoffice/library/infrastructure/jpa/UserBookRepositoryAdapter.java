package net.focik.homeoffice.library.infrastructure.jpa;

import lombok.AllArgsConstructor;
import net.focik.homeoffice.library.domain.model.EditionType;
import net.focik.homeoffice.library.domain.model.ReadingStatus;
import net.focik.homeoffice.library.domain.model.UserBook;
import net.focik.homeoffice.library.domain.port.secondary.UserBookRepository;
import net.focik.homeoffice.library.infrastructure.dto.UserBookDbDto;
import net.focik.homeoffice.library.infrastructure.mapper.JpaUserBookMapper;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Repository
@AllArgsConstructor
public class UserBookRepositoryAdapter implements UserBookRepository {

    private UserBookDtoRepository userBookDtoRepository;
    private final JpaUserBookMapper mapper;

    @Override
    public UserBook add(UserBook userBook) {
        UserBookDbDto userBookDbDto = mapper.toDto(userBook);
        if (userBookDbDto.getId() == 0){
            userBookDbDto.setId(null);
        }
        UserBookDbDto save = userBookDtoRepository.save(userBookDbDto);
        return mapper.toDomain(save);
    }

    @Override
    public UserBook edit(UserBook userBook) {
        UserBookDbDto userBookDbDto = mapper.toDto(userBook);
        UserBookDbDto save = userBookDtoRepository.save(userBookDbDto);
        return mapper.toDomain(save);
    }

    @Override
    public boolean delete(Integer id) {
        userBookDtoRepository.deleteById(id);
        return true;
    }

    @Override
    public List<UserBook> findAllByUserAndTitle(Long idUser, String title) {
        return userBookDtoRepository.findAllByUser_IdAndBook_TitleContainingIgnoreCase(idUser, title)
                .stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public List<UserBook> findAllByUser(Long idUser) {
        return userBookDtoRepository.findAllByUser_Id(idUser)
                .stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public List<UserBook> findAllByUserAndSeries(Long idUser, String title) {
        return userBookDtoRepository.findAllByUser_IdAndBook_Series_TitleContainingIgnoreCase(idUser, title)
                .stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public List<UserBook> findAllByBookstore(Integer idBookstore) {
        return userBookDtoRepository.findAllByBookstore_Id(idBookstore)
                .stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public List<UserBook> findAllByIdBook(Integer idBook) {
        return userBookDtoRepository.findAllByBook_Id(idBook)
                .stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public List<UserBook> findAllByUserAndReadStatus(Long idUser, ReadingStatus readingStatus) {
        List<UserBookDbDto> userBookDtos = userBookDtoRepository.findAllByReadingStatusAndUser_Id(readingStatus, idUser);
        return userBookDtos.stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public List<UserBook> findAllByUserAndReadStatusAndYear(Long idUser, ReadingStatus readingStatus, LocalDate startDate, LocalDate stopDate) {
        List<UserBookDbDto> userBookDtos = userBookDtoRepository.findAllByReadingStatusAndUser_IdAndReadToBetween(readingStatus, idUser, startDate, stopDate);
        return userBookDtos.stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public List<UserBook> findAllByUserAndAuthor(Long idUser, String query) {
        return userBookDtoRepository.findAllByUserIdAndAuthorName(idUser, query)
                .stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public List<Integer> findDistinctReadToYearsByUserId(Long id) {
        return userBookDtoRepository.findDistinctReadToYearsByUserId(id);
    }

    @Override
    public Optional<UserBook> findById(Integer id) {
        return userBookDtoRepository.findById(id)
                .map(mapper::toDomain);
    }

    @Override
    public Long countBooksByUserIdAndYearAndEditionType(Long id, Integer year, EditionType editionType) {
        return userBookDtoRepository.countBooksByUserIdAndYearAndEditionType(id, year, editionType);
    }

    @Override
    public Long countReadBooksByUserIdAndBookstoreId(Long id, Integer bookstoreId) {
        return userBookDtoRepository.countReadBooksByUserIdAndBookstoreId(id, bookstoreId);
    }

    @Override
    public Map<Integer, List<ReadingStatus>> findReadingStatusesByUserAndBooks(Long idUser, Collection<Integer> bookIds) {
        return userBookDtoRepository.findReadingStatusesByUserIdAndBookIds(idUser, bookIds)
                .stream()
                .filter(view -> view.getReadingStatus() != null)
                .collect(Collectors.groupingBy(UserBookDtoRepository.BookReadingStatusView::getBookId,
                        Collectors.mapping(UserBookDtoRepository.BookReadingStatusView::getReadingStatus,
                                Collectors.toList())));
    }

    @Override
    public Map<Integer, Map<ReadingStatus, Long>> countBooksBySeriesAndStatus(Long idUser) {
        Map<Integer, Map<ReadingStatus, Long>> result = new java.util.HashMap<>();
        for (Object[] row : userBookDtoRepository.countBooksBySeriesAndStatus(idUser)) {
            if (row[1] == null) continue;
            result.computeIfAbsent((Integer) row[0], id -> new java.util.EnumMap<>(ReadingStatus.class))
                    .put((ReadingStatus) row[1], (Long) row[2]);
        }
        return result;
    }

    @Override
    public Map<Integer, Map<ReadingStatus, Long>> countBooksByAuthorAndStatus(Long idUser) {
        Map<Integer, Map<ReadingStatus, Long>> result = new java.util.HashMap<>();
        for (Object[] row : userBookDtoRepository.countBooksByAuthorAndStatus(idUser)) {
            if (row[1] == null) continue;
            result.computeIfAbsent((Integer) row[0], id -> new java.util.EnumMap<>(ReadingStatus.class))
                    .put((ReadingStatus) row[1], (Long) row[2]);
        }
        return result;
    }

    @Override
    public Map<Integer, Map<ReadingStatus, Long>> countByBookstoreAndStatus(Long idUser) {
        Map<Integer, Map<ReadingStatus, Long>> result = new java.util.HashMap<>();
        for (Object[] row : userBookDtoRepository.countByBookstoreAndStatus(idUser)) {
            if (row[1] == null) continue;
            result.computeIfAbsent((Integer) row[0], id -> new java.util.EnumMap<>(ReadingStatus.class))
                    .put((ReadingStatus) row[1], (Long) row[2]);
        }
        return result;
    }

    @Override
    public List<UserBook> findAllByUserAndBookstore(Long idUser, Integer idBookstore) {
        return userBookDtoRepository.findAllByUser_IdAndBookstore_Id(idUser, idBookstore)
                .stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }
}
