package net.focik.homeoffice.energy.api;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.energy.api.dto.TariffDto;
import net.focik.homeoffice.energy.api.mapper.ApiEnergyBillMapper;
import net.focik.homeoffice.energy.domain.port.primary.DeleteTariffUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindTariffUseCase;
import net.focik.homeoffice.energy.domain.port.primary.SaveTariffUseCase;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/energy/tariff")
public class TariffController {

    private final FindTariffUseCase findTariffUseCase;
    private final SaveTariffUseCase saveTariffUseCase;
    private final DeleteTariffUseCase deleteTariffUseCase;
    private final ApiEnergyBillMapper mapper;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<List<TariffDto>> getTariffs() {
        return ResponseEntity.ok(findTariffUseCase.findAllTariffs().stream().map(mapper::toDto).toList());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<TariffDto> getTariff(@PathVariable Integer id) {
        return ResponseEntity.ok(mapper.toDto(findTariffUseCase.findTariff(id)));
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<TariffDto> addTariff(@RequestBody TariffDto tariff) {
        log.info("Request to add energy tariff {} from {}", tariff.name(), tariff.validFrom());
        return new ResponseEntity<>(mapper.toDto(saveTariffUseCase.addTariff(mapper.toDomain(tariff, null))), HttpStatus.CREATED);
    }

    /** Nowa wersja cennika z cen na rachunku; {@code validFrom} opcjonalnie (domyślnie początek ostatniego podokresu). */
    @PostMapping("/from-bill/{idBill}")
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<TariffDto> createFromBill(@PathVariable Integer idBill,
                                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate validFrom) {
        log.info("Request to create energy tariff from bill {} (valid from {})", idBill, validFrom);
        return new ResponseEntity<>(mapper.toDto(saveTariffUseCase.createFromBill(idBill, validFrom)), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<TariffDto> updateTariff(@PathVariable Integer id, @RequestBody TariffDto tariff) {
        log.info("Request to update energy tariff {}", id);
        return ResponseEntity.ok(mapper.toDto(saveTariffUseCase.updateTariff(mapper.toDomain(tariff, id))));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ENERGY_DELETE_ALL','ENERGY_DELETE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<Void> deleteTariff(@PathVariable Integer id) {
        log.info("Request to delete energy tariff {}", id);
        deleteTariffUseCase.deleteTariff(id);
        return ResponseEntity.noContent().build();
    }
}
