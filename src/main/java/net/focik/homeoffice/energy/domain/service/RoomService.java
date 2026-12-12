package net.focik.homeoffice.energy.domain.service;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.audit.AuditAction;
import net.focik.homeoffice.audit.AuditLog;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.exception.RoomAlreadyExistException;
import net.focik.homeoffice.energy.domain.exception.RoomNotFoundException;
import net.focik.homeoffice.energy.domain.model.MeterChannel;
import net.focik.homeoffice.energy.domain.model.Room;
import net.focik.homeoffice.energy.domain.model.RoomOverview;
import net.focik.homeoffice.energy.domain.port.primary.DeleteRoomUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindRoomUseCase;
import net.focik.homeoffice.energy.domain.port.primary.SaveRoomUseCase;
import net.focik.homeoffice.energy.domain.port.secondary.MeterChannelRepository;
import net.focik.homeoffice.energy.domain.port.secondary.RoomRepository;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RoomService implements FindRoomUseCase, SaveRoomUseCase, DeleteRoomUseCase {

    static final int MAX_NAME_LENGTH = 100;
    private static final Pattern COLOR = Pattern.compile("#[0-9a-f]{6}");

    private final RoomRepository roomRepository;
    private final MeterChannelRepository meterChannelRepository;

    @Override
    public Room findRoom(Integer id) {
        if (id == null) {
            throw new EnergyNotValidException("Brak id pokoju");
        }
        return roomRepository.findById(id)
                .orElseThrow(() -> new RoomNotFoundException("Nie ma pokoju o id " + id));
    }

    @Override
    public List<RoomOverview> findAllRooms() {
        Map<Integer, Long> channelsByRoom = meterChannelRepository.findAll().stream()
                .map(MeterChannel::getIdRoom)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(id -> id, Collectors.counting()));
        return roomRepository.findAll().stream()
                .sorted(Comparator.comparing(Room::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(r -> normalize(r.getName())))
                .map(room -> new RoomOverview(room, channelsByRoom.getOrDefault(room.getId(), 0L)))
                .toList();
    }

    @Override
    @AuditLog(action = AuditAction.CREATE, entityType = "EnergyRoom")
    public Room addRoom(Room room) {
        List<Room> all = roomRepository.findAll();
        Room toSave = validated(room, null, all);
        if (toSave.getSortOrder() == null) {
            int max = all.stream().map(Room::getSortOrder).filter(Objects::nonNull).max(Integer::compare).orElse(0);
            toSave.setSortOrder(max + 1);
        }
        return roomRepository.save(toSave);
    }

    @Override
    @AuditLog(action = AuditAction.UPDATE, entityType = "EnergyRoom")
    public Room updateRoom(Room room) {
        Room existing = findRoom(room == null ? null : room.getId());
        Room toSave = validated(room, existing.getId(), roomRepository.findAll());
        if (toSave.getSortOrder() == null) {
            toSave.setSortOrder(existing.getSortOrder());
        }
        return roomRepository.save(toSave);
    }

    @Override
    @AuditLog(action = AuditAction.DELETE, entityType = "EnergyRoom")
    public void deleteRoom(Integer id) {
        findRoom(id);
        roomRepository.delete(id);
    }

    private Room validated(Room room, Integer id, List<Room> all) {
        if (room == null) {
            throw new EnergyNotValidException("Brak danych pokoju");
        }
        String name = room.getName() == null ? "" : room.getName().trim().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            throw new EnergyNotValidException("Podaj nazwę pokoju");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new EnergyNotValidException("Nazwa pokoju może mieć najwyżej " + MAX_NAME_LENGTH + " znaków");
        }
        String key = normalize(name);
        all.stream()
                .filter(other -> !Objects.equals(other.getId(), id))
                .filter(other -> normalize(other.getName()).equals(key))
                .findFirst()
                .ifPresent(other -> {
                    throw new RoomAlreadyExistException("Taki pokój już jest: " + other.getName());
                });

        String color = room.getColor() == null ? null : room.getColor().trim().toLowerCase();
        if (color != null && color.isEmpty()) {
            color = null;
        }
        if (color != null && !COLOR.matcher(color).matches()) {
            throw new EnergyNotValidException("Kolor musi mieć postać #rrggbb");
        }
        return Room.builder().id(id).name(name).color(color).sortOrder(room.getSortOrder()).build();
    }

    /** Porównanie nazw bez wielkości liter, polskich znaków i nadmiarowych spacji ("Łazienka" == "lazienka"). */
    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(text.toLowerCase().replace('ł', 'l'), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}", "").replaceAll("\\s+", " ").trim();
    }
}
