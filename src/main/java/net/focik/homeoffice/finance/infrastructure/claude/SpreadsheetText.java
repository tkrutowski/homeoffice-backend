package net.focik.homeoffice.finance.infrastructure.claude;

import net.focik.homeoffice.finance.domain.exception.LoanNotValidException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Arkusz (XLSX / XLS) jako tekst dla modelu: każdy niepusty wiersz w osobnej linii, komórki rozdzielone
 * tabulatorem, wartości sformatowane jak w Excelu (daty, kwoty), formuły policzone.
 */
final class SpreadsheetText {

    private SpreadsheetText() {
    }

    static String toText(byte[] data, String fileName) {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(data))) {
            DataFormatter formatter = new DataFormatter(Locale.forLanguageTag("pl-PL"));
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            StringBuilder text = new StringBuilder();
            for (Sheet sheet : workbook) {
                List<String> lines = new ArrayList<>();
                for (Row row : sheet) {
                    List<String> cells = new ArrayList<>();
                    for (int c = 0; c < row.getLastCellNum(); c++) {
                        Cell cell = row.getCell(c);
                        cells.add(cell == null ? "" : formatter.formatCellValue(cell, evaluator).trim());
                    }
                    if (cells.stream().anyMatch(v -> !v.isEmpty()))
                        lines.add(String.join("\t", cells));
                }
                if (!lines.isEmpty()) {
                    text.append("Arkusz „").append(sheet.getSheetName()).append("”:\n");
                    lines.forEach(line -> text.append(line).append('\n'));
                }
            }
            return text.toString();
        } catch (IOException | RuntimeException e) {
            throw new LoanNotValidException("Nie udało się odczytać arkusza „" + fileName + "”: " + e.getMessage());
        }
    }
}
