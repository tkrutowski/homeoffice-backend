package net.focik.homeoffice.energy.api;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.energy.api.dto.RoomDto;
import net.focik.homeoffice.energy.api.mapper.ApiEnergyMapper;
import net.focik.homeoffice.energy.domain.model.Room;
import net.focik.homeoffice.energy.domain.port.primary.DeleteRoomUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindRoomUseCase;
import net.focik.homeoffice.energy.domain.port.primary.SaveRoomUseCase;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/energy/room")
public class RoomController {

    private final FindRoomUseCase findRoomUseCase;
    private final SaveRoomUseCase saveRoomUseCase;
    private final DeleteRoomUseCase deleteRoomUseCase;
    private final ApiEnergyMapper mapper;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<List<RoomDto>> getRooms() {
        List<RoomDto> rooms = findRoomUseCase.findAllRooms().stream().map(mapper::toDto).toList();
        log.info("Found {} energy rooms", rooms.size());
        return ResponseEntity.ok(rooms);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<RoomDto> getRoom(@PathVariable Integer id) {
        return ResponseEntity.ok(mapper.toDto(findRoomUseCase.findRoom(id)));
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<RoomDto> addRoom(@RequestBody RoomDto room) {
        log.info("Request to add energy room {}", room);
        Room added = saveRoomUseCase.addRoom(mapper.toDomain(room, null));
        return new ResponseEntity<>(mapper.toDto(added), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<RoomDto> updateRoom(@PathVariable Integer id, @RequestBody RoomDto room) {
        log.info("Request to update energy room {}: {}", id, room);
        return ResponseEntity.ok(mapper.toDto(saveRoomUseCase.updateRoom(mapper.toDomain(room, id))));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ENERGY_DELETE_ALL','ENERGY_DELETE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<Void> deleteRoom(@PathVariable Integer id) {
        log.info("Request to delete energy room {}", id);
        deleteRoomUseCase.deleteRoom(id);
        return ResponseEntity.noContent().build();
    }
}
