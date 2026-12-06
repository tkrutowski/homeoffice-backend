package net.focik.homeoffice.finance.domain.loan.schedule;

import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import net.focik.homeoffice.finance.domain.exception.LoanNotValidException;
import net.focik.homeoffice.finance.domain.loan.port.primary.ParseLoanScheduleUseCase;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/** Odczyt harmonogramu z banku: model AI czyta tabelę, {@link LoanScheduleNormalizer} ją sprawdza. Nic nie zapisuje. */
@Log4j2
@Component
@RequiredArgsConstructor
public class LoanScheduleFacade implements ParseLoanScheduleUseCase {

    private final LoanScheduleExtractorPort extractor;

    @Override
    public ParsedLoanSchedule parseSchedule(List<ScheduleDocument> documents, BigDecimal expectedPrincipal) {
        if (documents == null || documents.isEmpty())
            throw new LoanNotValidException("Dodaj plik z harmonogramem albo wklej jego treść.");

        LoanScheduleExtraction extraction = extractor.extract(documents);
        ParsedLoanSchedule parsed = LoanScheduleNormalizer.normalize(extraction, expectedPrincipal);
        log.info("Loan schedule parsed from {} document(s): {} installment(s), balance before payment: {}, {} warning(s)",
                documents.size(), parsed.installments().size(), parsed.balanceBeforePayment(), parsed.warnings().size());
        return parsed;
    }
}
