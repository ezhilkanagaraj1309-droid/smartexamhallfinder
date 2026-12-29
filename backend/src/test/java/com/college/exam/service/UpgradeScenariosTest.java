package com.college.exam.service;

import com.college.exam.config.AppProperties;
import com.college.exam.dto.UploadConfirmRequest;
import com.college.exam.dto.UploadConfirmResponse;
import com.college.exam.dto.UploadPreviewResponse;
import com.college.exam.dto.UploadPreviewRowDto;
import com.college.exam.model.ExamRecord;
import com.college.exam.model.UploadHistory;
import com.college.exam.repository.ExamRecordRepository;
import com.college.exam.repository.UploadHistoryRepository;
import com.college.exam.service.parser.ColumnMappingService;
import com.college.exam.service.parser.CsvDocumentParser;
import com.college.exam.service.parser.ExcelDocumentParser;
import com.college.exam.service.parser.OcrDocumentParser;
import com.college.exam.service.parser.ParsedTableData;
import com.college.exam.service.parser.PdfDocumentParser;
import com.college.exam.util.DateTimeParserUtil;
import com.college.exam.util.NormalizationUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class UpgradeScenariosTest {

    @TempDir
    Path tempDir;

    private List<ExamRecord> storedRecords;
    private List<UploadHistory> storedHistory;
    private OcrDocumentParser ocrParser;
    private DocumentUploadService uploadService;

    @BeforeEach
    void setUp() {
        storedRecords = new CopyOnWriteArrayList<>();
        storedHistory = new CopyOnWriteArrayList<>();

        AppProperties props = new AppProperties();
        props.getUpload().setStorageDir(tempDir.toString());
        props.getUpload().setPdfOnly(true);

        ColumnMappingService mappingService = new ColumnMappingService();
        ExcelDocumentParser excelParser = new ExcelDocumentParser(mappingService);
        CsvDocumentParser csvParser = new CsvDocumentParser(mappingService);
        ocrParser = Mockito.mock(OcrDocumentParser.class);
        PdfDocumentParser pdfParser = new PdfDocumentParser(mappingService, ocrParser);

        ExamRecordRepository examRepo = Mockito.mock(ExamRecordRepository.class);
        UploadHistoryRepository historyRepo = Mockito.mock(UploadHistoryRepository.class);

        when(examRepo.save(any(ExamRecord.class))).thenAnswer(inv -> {
            ExamRecord rec = inv.getArgument(0);
            if (rec.getId() == null) rec.setId("id-" + (storedRecords.size() + 1));
            storedRecords.removeIf(r -> r.getId().equals(rec.getId()));
            storedRecords.add(rec);
            return rec;
        });
        when(examRepo.findByRegisterNoNormalizedAndExamNameNormalizedAndExamDate(anyString(), anyString(), any(LocalDate.class)))
                .thenAnswer(inv -> {
                    String reg = inv.getArgument(0);
                    String exam = inv.getArgument(1);
                    LocalDate dt = inv.getArgument(2);
                    return storedRecords.stream()
                            .filter(r -> reg.equals(r.getRegisterNoNormalized())
                                    && exam.equals(r.getExamNameNormalized())
                                    && dt.equals(r.getExamDate()))
                            .findFirst();
                });
        when(examRepo.findByRegisterNoNormalizedAndExamNameNormalizedAndExamDateAndSubjectCodeNormalized(
                anyString(), anyString(), any(LocalDate.class), anyString()))
                .thenAnswer(inv -> {
                    String reg = inv.getArgument(0);
                    String exam = inv.getArgument(1);
                    LocalDate dt = inv.getArgument(2);
                    String code = inv.getArgument(3);
                    return storedRecords.stream()
                            .filter(r -> reg.equals(r.getRegisterNoNormalized())
                                    && exam.equals(r.getExamNameNormalized())
                                    && dt.equals(r.getExamDate())
                                    && code.equals(r.getSubjectCodeNormalized()))
                            .toList();
                });
        when(historyRepo.save(any(UploadHistory.class))).thenAnswer(inv -> {
            UploadHistory h = inv.getArgument(0);
            storedHistory.removeIf(x -> x.getId().equals(h.getId()));
            storedHistory.add(h);
            return h;
        });
        when(historyRepo.findById(anyString())).thenAnswer(inv -> {
            String id = inv.getArgument(0);
            return storedHistory.stream().filter(h -> id.equals(h.getId())).findFirst();
        });

        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        PrivatePdfStorageService storage = new PrivatePdfStorageService(props, mapper, historyRepo);
        CommonRecordValidationService validator = new CommonRecordValidationService(examRepo);
        UploadHistoryService historyService = new UploadHistoryService(historyRepo, storage);

        uploadService = new DocumentUploadService(
                props, excelParser, csvParser, pdfParser, ocrParser,
                mappingService, examRepo, historyRepo,
                validator, storage, historyService
        );
    }

    @Test
    void multiPagePdfWith50RecordsExtractsValidatesAndImportsAll50() throws Exception {
        byte[] pdfBytes;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            int recordNo = 1;
            for (int pageNum = 1; pageNum <= 3; pageNum++) {
                PDPage page = new PDPage();
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(PDType1Font.HELVETICA, 7.5f);
                    cs.setLeading(14f);
                    cs.newLineAtOffset(15, 760);
                    cs.showText("Student Name | Register No | Exam Name | Subject Name | Subject Code | Exam Date | Session | Start Time | End Time | Hall | Floor | Block | Seat No");
                    cs.newLine();
                    int limit = (pageNum == 3) ? 16 : 17;
                    for (int k = 0; k < limit; k++, recordNo++) {
                        cs.showText(String.format(
                                "Student %d | 00%04d | Semester Exam | DBMS | CS301 | 2027-01-15 | FN | 10:00 AM | 01:00 PM | H%d | First | A | S%02d",
                                recordNo, recordNo, pageNum, recordNo));
                        cs.newLine();
                    }
                    cs.showText("Page " + pageNum + " of 3");
                    cs.endText();
                }
            }
            doc.save(out);
            pdfBytes = out.toByteArray();
        }

        MockMultipartFile file = new MockMultipartFile("file", "multi_page_50.pdf", "application/pdf", pdfBytes);
        UploadPreviewResponse preview = uploadService.previewUpload(file, null, "admin@college.in");

        assertEquals(3, preview.getPageCount());
        assertEquals(50, preview.getTotalRows());
        assertEquals(50, preview.getValidRows());
        assertEquals(0, preview.getInvalidRows());
        assertEquals("000001", preview.getRows().get(0).getRegisterNo());
        assertEquals("Friday", preview.getRows().get(0).getExamDay());
        assertEquals("FN", preview.getRows().get(0).getSession());
        assertEquals("000050", preview.getRows().get(49).getRegisterNo());

        // Resume preview works even without in-memory cache
        UploadPreviewResponse resumed = uploadService.resumePreview(preview.getUploadId(), "admin@college.in");
        assertEquals(50, resumed.getTotalRows());

        UploadConfirmRequest req = new UploadConfirmRequest();
        req.setPreviewToken(preview.getPreviewToken());
        req.setRows(preview.getRows());
        UploadConfirmResponse confirmed = uploadService.confirmImport(req, "admin@college.in");

        assertEquals(50, confirmed.getInserted());
        assertEquals(0, confirmed.getFailed());
        assertEquals(50, storedRecords.size());
    }

    @Test
    void scannedPdfDelegatesToOcrAndDoesNotAutoSelectLowConfidenceRows() throws Exception {
        byte[] scannedBytes;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage());
            doc.addPage(new PDPage());
            doc.save(out);
            scannedBytes = out.toByteArray();
        }

        ParsedTableData ocrMock = new ParsedTableData();
        ocrMock.setHeaders(List.of("Student Name", "Register Number", "Exam Name", "Subject Name", "Subject Code", "Exam Date", "Session", "Start Time", "End Time", "Hall No", "Floor", "Block", "Seat No"));
        ocrMock.setRows(List.of(List.of("Arun", "00101", "Sem Exam", "Physics", "PH101", "2027-01-15", "FN", "10:00 AM", "01:00 PM", "H1", "First", "A", "S1")));
        ocrMock.setOcrUsed(true);
        ocrMock.setAverageOcrConfidence(48.5);
        ocrMock.setRowConfidences(List.of(48.5));
        ocrMock.setWarnings(new ArrayList<>(List.of("Low OCR confidence")));

        when(ocrParser.parseImages(anyList(), Mockito.anyInt(), anyString())).thenReturn(ocrMock);

        MockMultipartFile file = new MockMultipartFile("file", "scanned.pdf", "application/pdf", scannedBytes);
        UploadPreviewResponse preview = uploadService.previewUpload(file, null, "admin@college.in");

        assertTrue(preview.isOcrUsed());
        assertEquals(1, preview.getTotalRows());
        assertFalse(preview.getRows().get(0).isIncluded());
        assertEquals(UploadPreviewRowDto.ValidationStatus.WARNING, preview.getRows().get(0).getStatus());
    }

    @Test
    void normalizationPreservesLeadingZerosAndParsesExcelSerialDates() {
        assertEquals("000042", NormalizationUtil.normalizeRegisterNo("  000042.0 "));
        assertEquals(LocalDate.of(2026, 12, 28), DateTimeParserUtil.parseDate("46384"));
        assertEquals(LocalDate.of(2026, 5, 14), DateTimeParserUtil.parseDate("14th May 2026"));
        assertEquals(LocalDate.of(2026, 12, 29), DateTimeParserUtil.parseDate("12/29/2026"));
    }
}
