package com.college.exam.service.parser;

import com.college.exam.exception.FileProcessingException;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ExcelDocumentParserTest {

    private final ExcelDocumentParser parser = new ExcelDocumentParser(new ColumnMappingService());

    @Test
    void parsesXlsxWithBannerMergedCellsDatesAndMultipleSheets() throws Exception {
        byte[] bytes;
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s1 = wb.createSheet("Morning");
            s1.createRow(0).createCell(0).setCellValue("College Examination Seating");

            Row header = s1.createRow(1);
            String[] cols = {"Register Number", "Exam Name", "Exam Date", "Start Time", "End Time", "Hall No", "Block", "Floor", "Seat No", "Row"};
            for (int i = 0; i < cols.length; i++) {
                header.createCell(i).setCellValue(cols[i]);
            }

            CreationHelper helper = wb.getCreationHelper();
            CellStyle dateStyle = wb.createCellStyle();
            dateStyle.setDataFormat(helper.createDataFormat().getFormat("yyyy-mm-dd"));

            Row r1 = s1.createRow(2);
            r1.createCell(0).setCellValue("REG1001");
            r1.createCell(1).setCellValue("Operating Systems");
            var d1 = r1.createCell(2);
            d1.setCellValue(LocalDate.of(2026, 11, 20));
            d1.setCellStyle(dateStyle);
            r1.createCell(3).setCellValue("09:30 AM");
            r1.createCell(4).setCellValue("12:30 PM");
            r1.createCell(5).setCellValue("H-101");
            r1.createCell(6).setCellValue("Main");
            r1.createCell(7).setCellValue("1st");
            r1.createCell(8).setCellValue("A1");
            r1.createCell(9).setCellValue("1");

            // Row 3 shares merged Hall No (col 5) from Row 2
            Row r2 = s1.createRow(3);
            r2.createCell(0).setCellValue("REG1002");
            r2.createCell(1).setCellValue("Operating Systems");
            var d2 = r2.createCell(2);
            d2.setCellValue(LocalDate.of(2026, 11, 20));
            d2.setCellStyle(dateStyle);
            r2.createCell(3).setCellValue("09:30 AM");
            r2.createCell(4).setCellValue("12:30 PM");
            r2.createCell(6).setCellValue("Main");
            r2.createCell(7).setCellValue("1st");
            r2.createCell(8).setCellValue("A2");
            r2.createCell(9).setCellValue("1");
            s1.addMergedRegion(new CellRangeAddress(2, 3, 5, 5));

            // Sheet 2
            Sheet s2 = wb.createSheet("Afternoon");
            Row h2 = s2.createRow(0);
            h2.createCell(0).setCellValue("Reg No");
            h2.createCell(1).setCellValue("Hall");
            Row sr = s2.createRow(1);
            sr.createCell(0).setCellValue("REG2001");
            sr.createCell(1).setCellValue("H-202");

            wb.write(out);
            bytes = out.toByteArray();
        }

        ParsedTableData parsed = parser.parse(bytes, null, 100);
        assertEquals(List.of("Morning", "Afternoon"), parsed.getAvailableSheets());
        assertEquals("Morning", parsed.getSelectedSheet());
        assertEquals(2, parsed.getRows().size());
        assertEquals("REG1001", parsed.getRows().get(0).get(0));
        assertEquals("2026-11-20", parsed.getRows().get(0).get(2));
        assertEquals("H-101", parsed.getRows().get(1).get(5)); // resolved merged cell

        ParsedTableData sheet2 = parser.parse(bytes, "Afternoon", 100);
        assertEquals("Afternoon", sheet2.getSelectedSheet());
        assertEquals(1, sheet2.getRows().size());
        assertEquals("REG2001", sheet2.getRows().get(0).get(0));
    }

    @Test
    void parsesLegacyXlsFormat() throws Exception {
        byte[] bytes;
        try (Workbook wb = new HSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("Seats");
            Row h = s.createRow(0);
            h.createCell(0).setCellValue("Reg No");
            h.createCell(1).setCellValue("Exam");
            h.createCell(2).setCellValue("Seat No");
            Row r = s.createRow(1);
            r.createCell(0).setCellValue("REG3001");
            r.createCell(1).setCellValue("Computer Networks");
            r.createCell(2).setCellValue("B4");
            wb.write(out);
            bytes = out.toByteArray();
        }

        ParsedTableData parsed = parser.parse(bytes, null, 100);
        assertEquals(1, parsed.getRows().size());
        assertEquals("REG3001", parsed.getRows().get(0).get(0));
    }

    @Test
    void rejectsCorruptedExcelBytes() {
        assertThrows(FileProcessingException.class, () -> parser.parse("corrupted".getBytes(), null, 100));
    }
}
