package net.focik.homeoffice.energy.api;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.energy.api.dto.MeterChannelDto;
import net.focik.homeoffice.energy.api.mapper.ApiEnergyMapper;
import net.focik.homeoffice.energy.domain.model.MeterChannel;
import net.focik.homeoffice.energy.domain.model.NewMeterDevice;
import net.focik.homeoffice.energy.domain.port.primary.DeleteMeterChannelUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindMeterChannelUseCase;
import net.focik.homeoffice.energy.domain.port.primary.SaveMeterChannelUseCase;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/energy/channel")
public class MeterChannelController {

    private final FindMeterChannelUseCase findMeterChannelUseCase;
    private final SaveMeterChannelUseCase saveMeterChannelUseCase;
    private final DeleteMeterChannelUseCase deleteMeterChannelUseCase;
    private final ApiEnergyMapper mapper;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<List<MeterChannelDto>> getChannels() {
        List<MeterChannelDto> channels = findMeterChannelUseCase.findAllChannels().stream().map(mapper::toDto).toList();
        log.info("Found {} energy meter channels", channels.size());
        return ResponseEntity.ok(channels);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<MeterChannelDto> getChannel(@PathVariable Integer id) {
        return ResponseEntity.ok(mapper.toDto(findMeterChannelUseCase.findChannel(id)));
    }

    /** Dodaje kanały kilku urządzeń naraz (zaznaczone na liście skanu albo jedno urządzenie podane po IP). */
    @PostMapping
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<List<MeterChannelDto>> addChannels(@RequestBody List<NewMeterDevice> devices) {
        log.info("Request to add energy meter channels of {} device(s)", devices == null ? 0 : devices.size());
        List<MeterChannelDto> added = saveMeterChannelUseCase.addChannels(devices).stream().map(mapper::toDto).toList();
        return new ResponseEntity<>(added, HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<MeterChannelDto> updateChannel(@PathVariable Integer id, @RequestBody MeterChannelDto channel) {
        log.info("Request to update energy meter channel {}: {}", id, channel);
        MeterChannel current = findMeterChannelUseCase.findChannel(id);
        MeterChannel updated = saveMeterChannelUseCase.updateChannel(mapper.toDomain(channel, current));
        return ResponseEntity.ok(mapper.toDto(updated));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ENERGY_DELETE_ALL','ENERGY_DELETE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<Void> deleteChannel(@PathVariable Integer id) {
        log.info("Request to delete energy meter channel {}", id);
        deleteMeterChannelUseCase.deleteChannel(id);
        return ResponseEntity.noContent().build();
    }
}
