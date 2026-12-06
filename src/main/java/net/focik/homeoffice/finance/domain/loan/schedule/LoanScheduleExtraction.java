package net.focik.homeoffice.finance.domain.loan.schedule;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Surowy wynik odczytu harmonogramu przez model, przed kontrolami i normalizacją salda. */
public record LoanScheduleExtraction(boolean isSchedule, List<ExtractedScheduleRow> rows, BigDecimal loanAmount,
                                     BigDecimal interestRate, String interestRateType, BigDecimal rrso,
                                     LocalDate disbursementDate, List<String> notes) {
}
