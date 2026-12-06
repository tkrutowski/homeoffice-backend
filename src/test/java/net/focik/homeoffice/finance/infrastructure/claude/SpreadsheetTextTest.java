package net.focik.homeoffice.finance.infrastructure.claude;

import net.focik.homeoffice.finance.domain.exception.LoanNotValidException;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SpreadsheetTextTest {

    @Test
    @DisplayName("toText writes non-empty rows tab-separated with computed formulas")
    void toText_ShouldWriteRowsAndFormulas() throws IOException {
        byte[] data;
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Harmonogram");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Nr raty");
            header.createCell(1).setCellValue("Część kapitałowa");
            header.createCell(2).setCellValue("Część odsetkowa");
            header.createCell(3).setCellValue("Wysokość raty");
            Row row = sheet.createRow(2); // wiersz 1 pusty - pomijany
            row.createCell(0).setCellValue(1);
            row.createCell(1).setCellValue(94.43);
            row.createCell(2).setCellValue(373.26);
            row.createCell(3).setCellFormula("B3+C3");
            workbook.write(out);
            data = out.toByteArray();
        }

        String text = SpreadsheetText.toText(data, "harmonogram.xlsx");

        assertThat(text).isEqualTo("""
                Arkusz „Harmonogram”:
                Nr raty\tCzęść kapitałowa\tCzęść odsetkowa\tWysokość raty
                1\t94,43\t373,26\t467,69
                """);
    }

    @Test
    @DisplayName("toText rejects a file that is not a spreadsheet")
    void toText_ShouldRejectGarbage() {
        assertThatThrownBy(() -> SpreadsheetText.toText(new byte[]{1, 2, 3}, "zly.xlsx"))
                .isInstanceOf(LoanNotValidException.class)
                .hasMessageContaining("zly.xlsx");
    }
}
