package net.focik.homeoffice.finance.domain.loan.schedule;

import java.util.List;

public interface LoanScheduleExtractorPort {
    /**
     * Odczytuje harmonogram rat z dokumentów (razem - np. kilka zrzutów ekranu jednej tabeli).
     *
     * @throws net.focik.homeoffice.finance.domain.exception.LoanScheduleExtractionException model niedostępny
     * @throws net.focik.homeoffice.finance.domain.exception.LoanNotValidException           nieobsługiwany plik
     */
    LoanScheduleExtraction extract(List<ScheduleDocument> documents);
}
