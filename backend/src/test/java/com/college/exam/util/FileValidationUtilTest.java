package com.college.exam.util;

import com.college.exam.exception.FileProcessingException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class FileValidationUtilTest {

    private static final long MAX_BYTES = 5L * 1024L * 1024L;

    @Test
    void rejectsEmptyAndUnsupportedFiles() {
        MockMultipartFile empty = new MockMultipartFile("file", "seating.csv", "text/csv", new byte[0]);
        assertThrows(FileProcessingException.class, () -> FileValidationUtil.validate(empty, MAX_BYTES));

        MockMultipartFile exe = new MockMultipartFile("file", "malware.exe", "application/octet-stream", "MZ".getBytes());
        assertThrows(FileProcessingException.class, () -> FileValidationUtil.validate(exe, MAX_BYTES));
    }

    @Test
    void rejectsOversizedFile() {
        byte[] content = "a,b,c".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile csv = new MockMultipartFile("file", "big.csv", "text/csv", content);
        assertThrows(FileProcessingException.class, () -> FileValidationUtil.validate(csv, 2));
    }

    @Test
    void rejectsSpoofedMagicBytes() {
        MockMultipartFile fakePdf = new MockMultipartFile("file", "sheet.pdf", "application/pdf", "not a pdf".getBytes(StandardCharsets.UTF_8));
        assertThrows(FileProcessingException.class, () -> FileValidationUtil.validate(fakePdf, MAX_BYTES));

        MockMultipartFile fakeXlsx = new MockMultipartFile("file", "sheet.xlsx", "application/octet-stream", "plain text".getBytes(StandardCharsets.UTF_8));
        assertThrows(FileProcessingException.class, () -> FileValidationUtil.validate(fakeXlsx, MAX_BYTES));

        MockMultipartFile binaryCsv = new MockMultipartFile("file", "bad.csv", "text/csv", new byte[]{0x00, 0x01, 0x02});
        assertThrows(FileProcessingException.class, () -> FileValidationUtil.validate(binaryCsv, MAX_BYTES));
    }

    @Test
    void acceptsValidSignatures() {
        MockMultipartFile csv = new MockMultipartFile("file", "seating.csv", "text/csv", "Reg No,Hall\nTEST01,H1".getBytes(StandardCharsets.UTF_8));
        assertEquals(FileValidationUtil.SupportedFileType.CSV, FileValidationUtil.validate(csv, MAX_BYTES));

        MockMultipartFile pdf = new MockMultipartFile("file", "seating.pdf", "application/pdf", "%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII));
        assertEquals(FileValidationUtil.SupportedFileType.PDF, FileValidationUtil.validate(pdf, MAX_BYTES));

        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        MockMultipartFile png = new MockMultipartFile("file", "scan.png", "image/png", pngHeader);
        assertEquals(FileValidationUtil.SupportedFileType.IMAGE, FileValidationUtil.validate(png, MAX_BYTES));
    }

    @Test
    void sanitizesPathTraversalFilenames() {
        assertEquals("seating_list.csv", FileValidationUtil.sanitizeFilename("../../secret/seating_list.csv"));
    }
}
