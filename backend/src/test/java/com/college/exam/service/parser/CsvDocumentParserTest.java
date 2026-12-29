package com.college.exam.service.parser;

import com.college.exam.exception.FileProcessingException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class CsvDocumentParserTest {

    private final CsvDocumentParser parser = new CsvDocumentParser(new ColumnMappingService());

    @Test
    void parsesUtf8BomQuotedValuesAndBlankRows() {
        String csv = "\uFEFFRegister Number,Exam Name,Exam Date,Hall No,Seat No\n" +
                "\"REG01\",\"Algorithms, Part I\",2026-12-01,H1,S1\n" +
                "   ,,,,\n" +
                "REG02,\"Database Systems\",2026-12-02,H2,S2\n";

        ParsedTableData parsed = parser.parse(csv.getBytes(StandardCharsets.UTF_8), 100);
        assertEquals(2, parsed.getRows().size());
        assertEquals("Algorithms, Part I", parsed.getRows().get(0).get(1));
        assertEquals("REG02", parsed.getRows().get(1).get(0));
    }

    @Test
    void detectsSemicolonDelimiter() {
        String csv = "Reg No;Exam Name;Hall No;Seat No\nREG10;Physics;H3;C5\n";
        ParsedTableData parsed = parser.parse(csv.getBytes(StandardCharsets.UTF_8), 100);
        assertEquals(1, parsed.getRows().size());
        assertEquals("Physics", parsed.getRows().get(0).get(1));
        assertTrue(parsed.getWarnings().stream().anyMatch(w -> w.contains(";")));
    }

    @Test
    void rejectsBlankCsv() {
        assertThrows(FileProcessingException.class, () -> parser.parse("   \n ".getBytes(StandardCharsets.UTF_8), 100));
    }
}
