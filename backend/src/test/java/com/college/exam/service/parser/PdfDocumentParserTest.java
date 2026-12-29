package com.college.exam.service.parser;

import com.college.exam.exception.FileProcessingException;
import com.college.exam.util.DateTimeParserUtil;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PdfDocumentParserTest {

    private final OcrDocumentParser mockOcr = Mockito.mock(OcrDocumentParser.class);
    private final PdfDocumentParser parser = new PdfDocumentParser(new ColumnMappingService(), mockOcr);

    @Test
    void extractsPipeDelimitedTableFromTextBasedPdf() throws Exception {
        byte[] pdfBytes;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(PDType1Font.HELVETICA, 11);
                cs.setLeading(16f);
                cs.newLineAtOffset(40, 720);
                cs.showText("Exam Name: Discrete Mathematics");
                cs.newLine();
                cs.showText("Date: 2026-12-10");
                cs.newLine();
                cs.showText("Register Number | Hall No | Block | Floor | Seat No | Row");
                cs.newLine();
                cs.showText("REG501 | H10 | A | 2 | S12 | 3");
                cs.newLine();
                cs.showText("REG502 | H10 | A | 2 | S13 | 3");
                cs.endText();
            }
            doc.save(out);
            pdfBytes = out.toByteArray();
        }

        ParsedTableData parsed = parser.parse(pdfBytes, 100);
        assertFalse(parsed.isOcrUsed());
        assertEquals("Discrete Mathematics", parsed.getContextualMetadata().get(ColumnMappingService.EXAM_NAME));
        assertEquals(2, parsed.getRows().size());
        assertEquals("REG501", parsed.getRows().get(0).get(0));
        assertEquals("S13", parsed.getRows().get(1).get(4));
    }

    @Test
    void rejectsCorruptedPdfBytes() {
        assertThrows(FileProcessingException.class, () -> parser.parse("invalid".getBytes(), 100));
    }

    @Test
    void extractsMultiPageVectorGridTableWithWrappedHeadersAndCells() throws Exception {
        byte[] pdfBytes;
        String[] headers = {
                "Student Name", "Register Number", "Examination Name", "Subject Name",
                "Subject Code", "Examination", "Session", "Start Time",
                "End Time", "Hall Number", "Floor", "Block", "Seat Number"
        };
        float[] colWidths = {72, 62, 115, 92, 56, 56, 38, 52, 52, 56, 62, 50, 50};
        String[][][] pages = {
                {
                        {"Arun Kumar", "27IT001", "January 2027 Semester Examination", "Java Programming", "IT3501", "15-01-2027", "FN", "10:00 AM", "01:00 PM", "Hall 101", "Ground Floor", "A Block", "A01"},
                        {"Priya Devi", "27IT002", "January 2027 Semester Examination", "Database Management\nSystems", "IT3502", "15-01-2027", "FN", "10:00 AM", "01:00 PM", "Hall 101", "Ground Floor", "A Block", "A02"}
                },
                {
                        {"Preethi S", "27IT100", "January 2027 Semester Examination", "Software Engineering", "IT3505", "20-01-2027", "AN", "02:00 PM", "05:00 PM", "Hall 205", "First Floor", "B Block", "D25"}
                }
        };

        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int p = 0; p < pages.length; p++) {
                PDPage page = new PDPage(new PDRectangle(PDRectangle.A3.getHeight(), PDRectangle.A3.getWidth()));
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    float x0 = 40f;
                    float yTop = 740f;
                    float totalW = 0f;
                    for (float w : colWidths) totalW += w;

                    float headerH = 26f;
                    float[] rowHeights = new float[pages[p].length];
                    float totalH = headerH;
                    for (int r = 0; r < pages[p].length; r++) {
                        rowHeights[r] = pages[p][r][3].contains("\n") ? 24f : 16f;
                        totalH += rowHeights[r];
                    }

                    // Draw outer + internal grid lines
                    float y = yTop;
                    cs.moveTo(x0, y);
                    cs.lineTo(x0 + totalW, y);
                    y -= headerH;
                    cs.moveTo(x0, y);
                    cs.lineTo(x0 + totalW, y);
                    for (float rh : rowHeights) {
                        y -= rh;
                        cs.moveTo(x0, y);
                        cs.lineTo(x0 + totalW, y);
                    }
                    float cx = x0;
                    for (int c = 0; c <= colWidths.length; c++) {
                        cs.moveTo(cx, yTop);
                        cs.lineTo(cx, yTop - totalH);
                        if (c < colWidths.length) cx += colWidths[c];
                    }
                    cs.stroke();

                    // Header text (wrapped "Examination / Date")
                    cs.setFont(PDType1Font.HELVETICA_BOLD, 6.5f);
                    cx = x0;
                    for (int c = 0; c < headers.length; c++) {
                        cs.beginText();
                        if (c == 5) {
                            cs.newLineAtOffset(cx + 4, yTop - 10);
                            cs.showText("Examination");
                            cs.newLineAtOffset(0, -8);
                            cs.showText("Date");
                        } else {
                            cs.newLineAtOffset(cx + 4, yTop - 15);
                            cs.showText(headers[c]);
                        }
                        cs.endText();
                        cx += colWidths[c];
                    }

                    // Body rows
                    cs.setFont(PDType1Font.HELVETICA, 6.5f);
                    y = yTop - headerH;
                    for (int r = 0; r < pages[p].length; r++) {
                        cx = x0;
                        float rh = rowHeights[r];
                        for (int c = 0; c < pages[p][r].length; c++) {
                            String[] lines = pages[p][r][c].split("\n");
                            cs.beginText();
                            if (lines.length == 2) {
                                cs.newLineAtOffset(cx + 3, y - 9);
                                cs.showText(lines[0]);
                                cs.newLineAtOffset(0, -9);
                                cs.showText(lines[1]);
                            } else {
                                cs.newLineAtOffset(cx + 3, y - (rh / 2f + 2f));
                                cs.showText(lines[0]);
                            }
                            cs.endText();
                            cx += colWidths[c];
                        }
                        y -= rh;
                    }
                }
            }
            doc.save(out);
            pdfBytes = out.toByteArray();
        }

        ColumnMappingService mapper = new ColumnMappingService();
        ParsedTableData parsed = parser.parse(pdfBytes, 200);
        assertFalse(parsed.isOcrUsed());
        assertEquals(2, parsed.getPageCount());
        assertEquals(13, parsed.getHeaders().size());
        assertEquals("Examination Date", parsed.getHeaders().get(5));
        assertEquals(3, parsed.getRows().size());

        Map<String, Integer> map = mapper.detectMapping(parsed.getHeaders());
        assertEquals(13, map.size());
        assertFalse(mapper.isUncertainMapping(map));

        List<String> row2 = parsed.getRows().get(1);
        assertEquals("Priya Devi", row2.get(map.get(ColumnMappingService.STUDENT_NAME)));
        assertEquals("27IT002", row2.get(map.get(ColumnMappingService.REGISTER_NO)));
        assertEquals("Database Management Systems", row2.get(map.get(ColumnMappingService.SUBJECT_NAME)));
        assertEquals("IT3502", row2.get(map.get(ColumnMappingService.SUBJECT_CODE)));
        assertEquals("15-01-2027", row2.get(map.get(ColumnMappingService.EXAM_DATE)));
        assertEquals("FN", row2.get(map.get(ColumnMappingService.SESSION)));
        assertEquals("10:00 AM", row2.get(map.get(ColumnMappingService.START_TIME)));
        assertEquals("01:00 PM", row2.get(map.get(ColumnMappingService.END_TIME)));
        assertEquals("Hall 101", row2.get(map.get(ColumnMappingService.HALL_NUMBER)));
        assertEquals("Ground Floor", row2.get(map.get(ColumnMappingService.FLOOR)));
        assertEquals("A Block", row2.get(map.get(ColumnMappingService.BLOCK)));
        assertEquals("A02", row2.get(map.get(ColumnMappingService.SEAT_NUMBER)));

        List<String> row3 = parsed.getRows().get(2);
        assertEquals("Preethi S", row3.get(map.get(ColumnMappingService.STUDENT_NAME)));
        assertEquals("27IT100", row3.get(map.get(ColumnMappingService.REGISTER_NO)));
        assertEquals("D25", row3.get(map.get(ColumnMappingService.SEAT_NUMBER)));
    }

    @Test
    void extractsAll100RecordsFromUploadedTestPdfWhenPresent() throws Exception {
        Path realPdf = Path.of("..", "data", "uploads", "pdfs", "7ab8082d-6708-4196-b385-0b916e6232c4.pdf");
        if (!Files.exists(realPdf)) {
            return;
        }
        byte[] bytes = Files.readAllBytes(realPdf);
        ColumnMappingService mapper = new ColumnMappingService();
        ParsedTableData parsed = parser.parse(bytes, 500);
        assertEquals(3, parsed.getPageCount());
        assertEquals(13, parsed.getHeaders().size());
        assertEquals(100, parsed.getRows().size(), "Expected all 100 student records from the 3-page PDF");

        Map<String, Integer> map = mapper.detectMapping(parsed.getHeaders());
        String[] requiredKeys = {
                ColumnMappingService.STUDENT_NAME, ColumnMappingService.REGISTER_NO,
                ColumnMappingService.EXAM_NAME, ColumnMappingService.SUBJECT_NAME,
                ColumnMappingService.SUBJECT_CODE, ColumnMappingService.EXAM_DATE,
                ColumnMappingService.SESSION, ColumnMappingService.START_TIME,
                ColumnMappingService.END_TIME, ColumnMappingService.HALL_NUMBER,
                ColumnMappingService.FLOOR, ColumnMappingService.BLOCK,
                ColumnMappingService.SEAT_NUMBER
        };
        for (String key : requiredKeys) {
            assertTrue(map.containsKey(key), "Missing column mapping for " + key + " in headers " + parsed.getHeaders());
        }

        for (int i = 0; i < parsed.getRows().size(); i++) {
            List<String> row = parsed.getRows().get(i);
            for (String key : requiredKeys) {
                String val = row.get(map.get(key));
                assertNotNull(val, "Null " + key + " at row " + (i + 1));
                assertFalse(val.isBlank(), "Blank " + key + " at row " + (i + 1));
            }
            LocalDate date = DateTimeParserUtil.parseDate(row.get(map.get(ColumnMappingService.EXAM_DATE)));
            assertNotNull(date, "Invalid date at row " + (i + 1));
            assertNotNull(DateTimeParserUtil.deriveDayOfWeek(date));
        }

        // Spot-check first, wrapped, middle, page boundary, and last records
        assertEquals("Arun Kumar", parsed.getRows().get(0).get(map.get(ColumnMappingService.STUDENT_NAME)));
        assertEquals("27IT001", parsed.getRows().get(0).get(map.get(ColumnMappingService.REGISTER_NO)));
        assertEquals("A01", parsed.getRows().get(0).get(map.get(ColumnMappingService.SEAT_NUMBER)));

        assertEquals("Priya Devi", parsed.getRows().get(1).get(map.get(ColumnMappingService.STUDENT_NAME)));
        assertEquals("Database Management Systems", parsed.getRows().get(1).get(map.get(ColumnMappingService.SUBJECT_NAME)));

        assertEquals("27IT042", parsed.getRows().get(41).get(map.get(ColumnMappingService.REGISTER_NO)));
        assertEquals("27IT050", parsed.getRows().get(49).get(map.get(ColumnMappingService.REGISTER_NO)));
        assertEquals("27IT087", parsed.getRows().get(86).get(map.get(ColumnMappingService.REGISTER_NO)));
        assertEquals("Preethi S", parsed.getRows().get(99).get(map.get(ColumnMappingService.STUDENT_NAME)));
        assertEquals("27IT100", parsed.getRows().get(99).get(map.get(ColumnMappingService.REGISTER_NO)));
        assertEquals("D25", parsed.getRows().get(99).get(map.get(ColumnMappingService.SEAT_NUMBER)));
    }
}
