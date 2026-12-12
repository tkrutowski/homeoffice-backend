package net.focik.homeoffice.energy.api;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.energy.domain.model.ManualMeterReading;
import net.focik.homeoffice.energy.domain.model.MeterReadingRow;
import net.focik.homeoffice.energy.domain.model.ReadingInterval;
import net.focik.homeoffice.energy.domain.port.primary.DeleteMeterReadingUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindMeterReadingUseCase;
import net.focik.homeoffice.energy.domain.port.primary.SaveMeterReadingUseCase;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Odczyty głównego licznika: ręczne (CRUD) + z rachunków (tylko odczyt). */
@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/energy/reading")
public class MeterReadingController {

    private final FindMeterReadingUseCase findMeterReadingUseCase;
    private final SaveMeterReadingUseCase saveMeterReadingUseCase;
    private final DeleteMeterReadingUseCase deleteMeterReadingUseCase;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<List<MeterReadingRow>> getReadings(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(findMeterReadingUseCase.findReadings(from, to));
    }

    /** Zużycie między kolejnymi odczytami i porównanie z pomiarami Shelly ("niezmierzone"). */
    @GetMapping("/intervals")
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<List<ReadingInterval>> getIntervals(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(findMeterReadingUseCase.findIntervals(from, to));
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<ManualMeterReading> addReading(@RequestBody ManualMeterReading reading) {
        log.info("Request to add meter reading {} on {}", reading.getValueKwh(), reading.getReadingDate());
        reading.setId(null);
        return new ResponseEntity<>(saveMeterReadingUseCase.addReading(reading), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<ManualMeterReading> updateReading(@PathVariable Integer id, @RequestBody ManualMeterReading reading) {
        reading.setId(id);
        return ResponseEntity.ok(saveMeterReadingUseCase.updateReading(reading));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ENERGY_DELETE_ALL','ENERGY_DELETE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<Void> deleteReading(@PathVariable Integer id) {
        log.info("Request to delete meter reading {}", id);
        deleteMeterReadingUseCase.deleteReading(id);
        return ResponseEntity.noContent().build();
    }
}
