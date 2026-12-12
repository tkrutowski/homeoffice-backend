package net.focik.homeoffice.energy.api;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.energy.api.dto.BillAnalysisDto;
import net.focik.homeoffice.energy.api.dto.BillDto;
import net.focik.homeoffice.energy.api.mapper.ApiEnergyBillMapper;
import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import net.focik.homeoffice.energy.domain.model.BillDocument;
import net.focik.homeoffice.energy.domain.port.primary.DeleteBillUseCase;
import net.focik.homeoffice.energy.domain.port.primary.FindBillUseCase;
import net.focik.homeoffice.energy.domain.port.primary.SaveBillUseCase;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

/**
 * Rachunki za prąd - tylko do analizy (płatność jest w Finansach - Opłaty). Oryginał PDF frontend wgrywa istniejącym
 * {@code POST /api/v1/file/ENERGY_BILLS} i podaje adres w {@code fileUrl}.
 */
@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/energy/bill")
public class BillController {

    private final FindBillUseCase findBillUseCase;
    private final SaveBillUseCase saveBillUseCase;
    private final DeleteBillUseCase deleteBillUseCase;
    private final ApiEnergyBillMapper mapper;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<List<BillDto>> getBills() {
        return ResponseEntity.ok(findBillUseCase.findAllBills().stream().map(mapper::toDto).toList());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ENERGY_READ_ALL','ENERGY_READ') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<BillAnalysisDto> getBill(@PathVariable Integer id) {
        return ResponseEntity.ok(mapper.toDto(findBillUseCase.analyzeBill(id)));
    }

    /** Odczyt PDF / zdjęcia przez Claude - nic nie zapisuje; zwraca podgląd z kontrolą (multipart {@code file}). */
    @PostMapping(value = "/parse", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<BillAnalysisDto> parseBill(@RequestPart("file") MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new EnergyNotValidException("Wybierz plik rachunku (PDF albo zdjęcie)");
        }
        log.info("Request to parse energy bill {} ({} B)", file.getOriginalFilename(), file.getSize());
        BillDocument document = new BillDocument(file.getBytes(), file.getContentType(), file.getOriginalFilename());
        return ResponseEntity.ok(mapper.toDto(saveBillUseCase.parseBill(document)));
    }

    /** Kontrola rachunku z formularza (po poprawkach w podglądzie) - nic nie zapisuje. */
    @PostMapping("/check")
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<BillAnalysisDto> checkBill(@RequestBody BillDto bill) {
        return ResponseEntity.ok(mapper.toDto(saveBillUseCase.checkBill(mapper.toDomain(bill, bill.id()))));
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<BillAnalysisDto> addBill(@RequestBody BillDto bill) {
        log.info("Request to add energy bill {}..{}", bill.periodFrom(), bill.periodTo());
        return new ResponseEntity<>(mapper.toDto(saveBillUseCase.addBill(mapper.toDomain(bill, null))), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ENERGY_WRITE_ALL','ENERGY_WRITE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<BillAnalysisDto> updateBill(@PathVariable Integer id, @RequestBody BillDto bill) {
        log.info("Request to update energy bill {}", id);
        return ResponseEntity.ok(mapper.toDto(saveBillUseCase.updateBill(mapper.toDomain(bill, id))));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ENERGY_DELETE_ALL','ENERGY_DELETE') or hasRole('ROLE_ADMIN')")
    public ResponseEntity<Void> deleteBill(@PathVariable Integer id) {
        log.info("Request to delete energy bill {}", id);
        deleteBillUseCase.deleteBill(id);
        return ResponseEntity.noContent().build();
    }
}
