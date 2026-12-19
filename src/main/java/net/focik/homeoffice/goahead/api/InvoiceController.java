package net.focik.homeoffice.goahead.api;

import tools.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.async.AsyncTask;
import net.focik.homeoffice.async.AsyncTaskStartResponse;
import net.focik.homeoffice.goahead.api.dto.BasicDto;
import net.focik.homeoffice.goahead.api.dto.InvoiceDto;
import net.focik.homeoffice.goahead.api.dto.SettlementDateRequest;
import net.focik.homeoffice.goahead.api.dto.ZusDraDataDto;
import net.focik.homeoffice.goahead.api.mapper.ApiInvoiceMapper;
import net.focik.homeoffice.goahead.domain.invoice.Invoice;
import net.focik.homeoffice.goahead.domain.invoice.InvoiceFacade;
import net.focik.homeoffice.goahead.domain.invoice.KsefInvoiceImportJobService;
import net.focik.homeoffice.goahead.domain.invoice.KsefJobService;
import net.focik.homeoffice.goahead.domain.invoice.PdfJobService;
import net.focik.homeoffice.goahead.domain.invoice.ZusDraJobService;
import net.focik.homeoffice.goahead.domain.invoice.ksef.model.FindKsefInvoiceRequest;
import net.focik.homeoffice.goahead.domain.invoice.ksef.model.InvoiceKsefDto;
import net.focik.homeoffice.goahead.domain.invoice.port.primary.AddInvoiceUseCase;
import net.focik.homeoffice.goahead.domain.invoice.port.primary.DeleteInvoiceUseCase;
import net.focik.homeoffice.goahead.domain.invoice.port.primary.GetInvoiceUseCase;
import net.focik.homeoffice.goahead.domain.invoice.port.primary.UpdateInvoiceUseCase;
import net.focik.homeoffice.utils.exceptions.ExceptionHandling;
import net.focik.homeoffice.utils.exceptions.HttpResponse;
import net.focik.homeoffice.utils.share.PaymentMethod;
import net.focik.homeoffice.utils.share.PaymentStatus;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.springframework.http.HttpStatus.OK;

@Slf4j
@RestController
@AllArgsConstructor
@RequestMapping("/api/goahead/invoice")
//@CrossOrigin
public class InvoiceController extends ExceptionHandling {

    public static final String MAPPED_INVOICE_DTO_TO_DOMAIN_OBJECT = "Mapped InvoiceDto to domain object: {}";
    private final GetInvoiceUseCase getInvoiceUseCase;
    private final AddInvoiceUseCase addInvoiceUseCase;
    private final UpdateInvoiceUseCase updateInvoiceUseCase;
    private final DeleteInvoiceUseCase deleteInvoiceUseCase;
    private final KsefJobService ksefJobService;
    private final KsefInvoiceImportJobService ksefInvoiceImportJobService;
    private final PdfJobService pdfJobService;
    private final ZusDraJobService zusDraJobService;
    private final ApiInvoiceMapper mapper;
    private final InvoiceFacade invoiceFacade;
    private final ObjectMapper objectMapper;

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_READ_ALL','GOAHEAD_READ')")
    ResponseEntity<InvoiceDto> getById(@PathVariable int id) {
        log.info("Request to get invoice by id: {}", id);
        Invoice invoice = getInvoiceUseCase.findById(id);

        if (invoice == null) {
            log.warn("No invoice found with id: {}", id);
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
        log.info("Invoice found: {}", invoice);
        InvoiceDto dto = mapper.toDto(invoice);
        log.debug("Mapped found invoice to InvoiceDto: {}", dto);
        return new ResponseEntity<>(dto, HttpStatus.OK);
    }

    @GetMapping("/page")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_READ_ALL','GOAHEAD_READ')")
    ResponseEntity<Page<InvoiceDto>> getInvoicesPage(
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            @RequestParam(name = "sort", defaultValue = "number") String sortField,
            @RequestParam(name = "direction", defaultValue = "DESC") String sortDirection,
            @RequestParam(name = "globalFilter", required = false) String globalFilter,
            @RequestParam(name = "idCustomer", required = false) Integer idCustomer,
            @RequestParam(name = "sellDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate sellDate,
            @RequestParam(name = "dateComparisonType", required = false, defaultValue = "EQUALS") String dateComparisonType,
            @RequestParam(name = "amount", required = false) BigDecimal amount,
            @RequestParam(name = "amountComparisonType", required = false, defaultValue = "EQUALS") String amountComparisonType,
            @RequestParam(name = "status", required = false) PaymentStatus status
    ) {
        log.info("Request to get invoices page with page: {}, size: {}, sort: {}, direction: {}, globalFilter: {}, idCustomer: {}, date: {}, dateComparisonType: {}, amount: {}, amountComparisonType: {}, status: {}",
                page, size, sortField, sortDirection, globalFilter, idCustomer, sellDate, dateComparisonType, amount, amountComparisonType, status);

        Page<Invoice> invoicesPage = getInvoiceUseCase.findInvoicesPageableWithFilters(
                page, size, sortField, sortDirection, globalFilter, idCustomer,
                sellDate, dateComparisonType, amount, amountComparisonType, status);

        Page<InvoiceDto> dtoPage = invoicesPage.map(mapper::toDto);

        log.debug("Found {} invoices on page {} of {}",
                dtoPage.getNumberOfElements(),
                dtoPage.getNumber(),
                dtoPage.getTotalPages());

        return ResponseEntity.ok(dtoPage);
    }

    @PostMapping("/pdf")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_READ_ALL','GOAHEAD_READ')")
    public ResponseEntity<AsyncTaskStartResponse> generateAndSavePdfById(@RequestBody List<Integer> invoicesIds) {
        log.info("Request to generate PDF and save to S3 for {} invoices", invoicesIds.size());
        
        String jobId = pdfJobService.startJob(invoicesIds);
        
        return new ResponseEntity<>(new AsyncTaskStartResponse(jobId), HttpStatus.ACCEPTED);
    }
    
    @GetMapping("/pdf/jobs/{jobId}")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_READ_ALL','GOAHEAD_READ')")
    public ResponseEntity<AsyncTask> getPdfJobStatus(@PathVariable String jobId) {
        log.info("Request to get PDF job status for jobId: {}", jobId);
        
        AsyncTask jobStatus = pdfJobService.getJobStatus(jobId);
        
        if (jobStatus == null) {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
        
        return new ResponseEntity<>(jobStatus, HttpStatus.OK);
    }

    @GetMapping("/number/{year}")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_READ_ALL','GOAHEAD_READ')")
    ResponseEntity<Integer> getInvoiceNumber(@PathVariable int year) {
        log.info("Request to get new invoice number for the year: {}", year);
        int newInvoiceNumber = getInvoiceUseCase.getNewInvoiceNumber(year);
        log.info("Generated new invoice number: {} for the year: {}", newInvoiceNumber, year);

        return new ResponseEntity<>(newInvoiceNumber, HttpStatus.OK);
    }

    @GetMapping("/status")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_READ_ALL','GOAHEAD_READ')")
    ResponseEntity<Map<Integer, List<BigDecimal>>> getStatistics() {
        Map<Integer, List<BigDecimal>> statistic = getInvoiceUseCase.getStatistic();

        return ResponseEntity.ok(statistic);
    }

    @GetMapping("/status/{year}")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_READ_ALL','GOAHEAD_READ')")
    ResponseEntity<Map<Integer, List<BigDecimal>>> getStatisticsByCustomer(@PathVariable int year) {
        Map<Integer, List<BigDecimal>> statistic = getInvoiceUseCase.getStatisticByCustomer(year);

        return ResponseEntity.ok(statistic);
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('GOAHEAD_WRITE_ALL','GOAHEAD_WRITE')")
    public ResponseEntity<InvoiceDto> addInvoice(@RequestBody InvoiceDto invoiceDto) {
        log.info("Request to add a new invoice received with data: {}", invoiceDto);
        Invoice invoice = mapper.toDomain(invoiceDto);
        log.debug(MAPPED_INVOICE_DTO_TO_DOMAIN_OBJECT, invoice);

        Invoice result = addInvoiceUseCase.addInvoice(invoice);
        log.info("Invoice added successfully: {}", result);

        InvoiceDto dto = mapper.toDto(result);
        log.debug("Mapped added invoice to InvoiceDto: {}", dto);
        return new ResponseEntity<>(dto, HttpStatus.CREATED);
    }

    @PutMapping
    @PreAuthorize("hasAnyAuthority('GOAHEAD_WRITE_ALL','GOAHEAD_WRITE')")
    public ResponseEntity<?> updateInvoice(@RequestBody InvoiceDto invoiceDto) {
        log.info("Request to edit a computer received with data: {}", invoiceDto);

        // Pobieramy aktualny stan faktury z bazy, aby sprawdzić czy ma numer KSeF
        Invoice existingInvoice = getInvoiceUseCase.findById(invoiceDto.getId());
        if (existingInvoice != null && existingInvoice.getKsefNumber() != null) {
            log.warn("Attempt to update invoice with KSeF number: {}", existingInvoice.getKsefNumber());
            return response(HttpStatus.BAD_REQUEST, "Faktura została już wysłana do KSeF. Aby dokonać zmian, należy wystawić fakturę korygującą.");
        }

        Invoice invoiceToUpdate = mapper.toDomain(invoiceDto);
        log.debug(MAPPED_INVOICE_DTO_TO_DOMAIN_OBJECT, invoiceToUpdate);

        Invoice updatedInvoice = updateInvoiceUseCase.updateInvoice(invoiceToUpdate);
        log.info("Invoice updated successfully: {}", updatedInvoice);

        InvoiceDto dto = mapper.toDto(updatedInvoice);
        log.debug("Mapped updated invoice to InvoiceDto: {}", dto);
        return new ResponseEntity<>(dto, HttpStatus.OK);
    }

    @DeleteMapping("/{idInvoice}")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_DELETE_ALL','GOAHEAD_DELETE')")
    public void deleteInvoice(@PathVariable int idInvoice) {
        log.info("Request to delete invoice with id: {}", idInvoice);
        deleteInvoiceUseCase.deleteInvoice(idInvoice);
        log.info("Invoice with id {} deleted successfully.", idInvoice);
    }

    @PutMapping("/paymentstatus/{id}")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_WRITE_ALL','GOAHEAD_WRITE')")
    public void updatePaymentStatus(@PathVariable int id,  @RequestBody BasicDto basicDto) {
        log.info("Request to update payment status for invoice with id: {}", id);
        updateInvoiceUseCase.updatePaymentStatus(id, PaymentStatus.valueOf(basicDto.getValue()));
        log.info("Payment status updated successfully for invoice with id: {} to status: {}", id, basicDto.getValue());
    }

    @GetMapping("/paymenttype")
    ResponseEntity<List<PaymentMethod>> getPaymentTypes() {
        log.info("Request to get all payment types.");
        List<PaymentMethod> paymentTypes = List.of(PaymentMethod.values());
        log.info("Found {} payment types.", paymentTypes.size());
        return new ResponseEntity<>(paymentTypes, OK);
    }

    @PutMapping("/ksef")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_WRITE_ALL','GOAHEAD_WRITE')")
    public ResponseEntity<AsyncTaskStartResponse> addInvoiceToKsef(@RequestBody List<Integer> invoicesIds) {
        log.info("Request to send {} invoices to KSeF", invoicesIds.size());
        
        String jobId = ksefJobService.startJob(invoicesIds);
        
        return new ResponseEntity<>(new AsyncTaskStartResponse(jobId), HttpStatus.ACCEPTED);
    }
    
    @GetMapping("/ksef/jobs/{jobId}")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_READ_ALL','GOAHEAD_READ')")
    public ResponseEntity<AsyncTask> getKsefJobStatus(@PathVariable String jobId) {
        log.info("Request to get KSeF job status for jobId: {}", jobId);
        
        AsyncTask jobStatus = ksefJobService.getJobStatus(jobId);
        
        if (jobStatus == null) {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
        
        return new ResponseEntity<>(jobStatus, HttpStatus.OK);
    }

    @PostMapping("/ksef/import")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_WRITE_ALL','GOAHEAD_WRITE')")
    public ResponseEntity<AsyncTaskStartResponse> importKsefInvoices(@RequestBody FindKsefInvoiceRequest request) {
        log.info("Request to import KSeF invoices from {} to {}", request.fromDate(), request.toDate());

        String jobId = ksefInvoiceImportJobService.startJob(request.fromDate(), request.toDate());

        return new ResponseEntity<>(new AsyncTaskStartResponse(jobId), HttpStatus.ACCEPTED);
    }

    @GetMapping("/ksef/import/jobs/{jobId}")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_READ_ALL','GOAHEAD_READ')")
    public ResponseEntity<AsyncTask> getKsefImportJobStatus(@PathVariable String jobId) {
        log.info("Request to get KSeF invoice import job status for jobId: {}", jobId);

        AsyncTask jobStatus = ksefInvoiceImportJobService.getJobStatus(jobId);

        if (jobStatus == null) {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }

        return new ResponseEntity<>(jobStatus, HttpStatus.OK);
    }

    @GetMapping("/ksef")
    public ResponseEntity<List<InvoiceKsefDto>> findTestInvoices(@RequestBody FindKsefInvoiceRequest request)  {
        log.info("Test");
        List<InvoiceKsefDto> ksefInvoices = getInvoiceUseCase.findKsefInvoices(request.fromDate(), request.toDate());
        return new ResponseEntity<>(ksefInvoices, HttpStatus.OK);
     }

    @PostMapping("/zus-dra")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_READ_ALL','GOAHEAD_READ')")
    public ResponseEntity<AsyncTaskStartResponse> prepareZusDraData(
            @RequestBody SettlementDateRequest request) {
        log.info("Request to prepare ZUS DRA data for settlement date: {}", request.getSettlementDate());

        String jobId = zusDraJobService.startJob(request.getSettlementDate());

        return new ResponseEntity<>(new AsyncTaskStartResponse(jobId), HttpStatus.ACCEPTED);
    }

    @GetMapping("/zus-dra/jobs/{jobId}")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_READ_ALL','GOAHEAD_READ')")
    public ResponseEntity<AsyncTask> getZusDraJobStatus(@PathVariable String jobId) {
        log.info("Request to get ZUS DRA job status for jobId: {}", jobId);

        AsyncTask jobStatus = zusDraJobService.getJobStatus(jobId);

        if (jobStatus == null) {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }

        return new ResponseEntity<>(jobStatus, HttpStatus.OK);
    }

    @GetMapping("/zus-dra/jobs/{jobId}/result")
    @PreAuthorize("hasAnyAuthority('GOAHEAD_READ_ALL','GOAHEAD_READ')")
    public ResponseEntity<ZusDraDataDto> getZusDraJobResult(@PathVariable String jobId) {
        log.info("Request to get ZUS DRA job result for jobId: {}", jobId);

        AsyncTask jobStatus = zusDraJobService.getJobStatus(jobId);

        if (jobStatus == null) {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }

        if (jobStatus.getTextractResultJson() == null || jobStatus.getTextractResultJson().isEmpty()) {
            log.warn("No result available for jobId {}", jobId);
            return new ResponseEntity<>(HttpStatus.NO_CONTENT);
        }

        try {
            ZusDraDataDto result = objectMapper.readValue(jobStatus.getTextractResultJson(), ZusDraDataDto.class);
            log.info("Returning ZUS DRA result for jobId {}", jobId);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Error deserializing ZUS DRA result for jobId {}: {}", jobId, e.getMessage(), e);
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private ResponseEntity<HttpResponse> response(HttpStatus status, String message) {
        HttpResponse body = new HttpResponse(status.value(), status, status.getReasonPhrase(), message);
        return new ResponseEntity<>(body, status);
    }

    @GetMapping("/ksef/test")
    public ResponseEntity<HttpResponse> test()  {
        log.info("Test");
        invoiceFacade.test();
        return new ResponseEntity<>(HttpStatus.OK);
    }
}