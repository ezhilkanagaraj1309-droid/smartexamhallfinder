package com.college.exam.service;

import com.college.exam.config.AppProperties;
import com.college.exam.dto.UploadConfirmRequest;
import com.college.exam.dto.UploadConfirmResponse;
import com.college.exam.dto.UploadPreviewResponse;
import com.college.exam.dto.UploadPreviewRowDto;
import com.college.exam.exception.FileProcessingException;
import com.college.exam.model.ExamRecord;
import com.college.exam.model.UploadHistory;
import com.college.exam.repository.ExamRecordRepository;
import com.college.exam.repository.UploadHistoryRepository;
import com.college.exam.service.parser.ColumnMappingService;
import com.college.exam.service.parser.CsvDocumentParser;
import com.college.exam.service.parser.ExcelDocumentParser;
import com.college.exam.service.parser.OcrDocumentParser;
import com.college.exam.service.parser.PdfDocumentParser;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class DocumentUploadServiceTest {

    @TempDir
    Path tempDir;

    private List<ExamRecord> records;
    private List<UploadHistory> historyList;
    private PrivatePdfStorageService storageService;
    private DocumentUploadService uploadService;

    @BeforeEach
    void setUp() {
        records = new CopyOnWriteArrayList<>();
        historyList = new CopyOnWriteArrayList<>();

        AppProperties props = new AppProperties();
        props.getUpload().setStorageDir(tempDir.toString());
        props.getUpload().setPdfOnly(true);

        ColumnMappingService mappingService = new ColumnMappingService();
        ExcelDocumentParser excelParser = new ExcelDocumentParser(mappingService);
        CsvDocumentParser csvParser = new CsvDocumentParser(mappingService);
        OcrDocumentParser ocrParser = Mockito.mock(OcrDocumentParser.class);
        PdfDocumentParser pdfParser = new PdfDocumentParser(mappingService, ocrParser);

        ExamRecordRepository examRepo = Mockito.mock(ExamRecordRepository.class);
        UploadHistoryRepository historyRepo = Mockito.mock(UploadHistoryRepository.class);

        when(examRepo.save(any(ExamRecord.class))).thenAnswer(inv -> {
            ExamRecord rec = inv.getArgument(0);
            if (rec.getId() == null) rec.setId("rec-" + (records.size() + 1));
            records.removeIf(r -> r.getId().equals(rec.getId()));
            records.add(rec);
            return rec;
        });
        when(examRepo.findByRegisterNoNormalizedAndExamNameNormalizedAndExamDate(anyString(), anyString(), any(LocalDate.class)))
                .thenAnswer(inv -> {
                    String reg = inv.getArgument(0);
                    String exam = inv.getArgument(1);
                    LocalDate date = inv.getArgument(2);
                    return records.stream()
                            .filter(r -> reg.equals(r.getRegisterNoNormalized())
                                    && exam.equals(r.getExamNameNormalized())
                                    && date.equals(r.getExamDate()))
                            .findFirst();
                });
        when(examRepo.findByRegisterNoNormalizedAndExamNameNormalizedAndExamDateAndSubjectCodeNormalized(
                anyString(), anyString(), any(LocalDate.class), anyString()))
                .thenAnswer(inv -> {
                    String reg = inv.getArgument(0);
                    String exam = inv.getArgument(1);
                    LocalDate date = inv.getArgument(2);
                    String code = inv.getArgument(3);
                    return records.stream()
                            .filter(r -> reg.equals(r.getRegisterNoNormalized())
                                    && exam.equals(r.getExamNameNormalized())
                                    && date.equals(r.getExamDate())
                                    && code.equals(r.getSubjectCodeNormalized()))
                            .toList();
                });
        when(examRepo.deleteByUploadBatchId(anyString())).thenAnswer(inv -> {
            String batch = inv.getArgument(0);
            long before = records.size();
            records.removeIf(r -> batch.equals(r.getUploadBatchId()));
            return before - records.size();
        });

        when(historyRepo.save(any(UploadHistory.class))).thenAnswer(inv -> {
            UploadHistory h = inv.getArgument(0);
            historyList.removeIf(x -> x.getId().equals(h.getId()));
            historyList.add(h);
            return h;
        });
        when(historyRepo.findById(anyString())).thenAnswer(inv -> {
            String id = inv.getArgument(0);
            return historyList.stream().filter(h -> id.equals(h.getId())).findFirst();
        });
        when(historyRepo.countByStoredFileName(anyString())).thenAnswer(inv -> {
            String name = inv.getArgument(0);
            return historyList.stream().filter(h -> name.equals(h.getStoredFileName())).count();
        });

        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        storageService = new PrivatePdfStorageService(props, mapper, historyRepo);
        CommonRecordValidationService validationService = new CommonRecordValidationService(examRepo);
        UploadHistoryService historyService = new UploadHistoryService(historyRepo, storageService);

        uploadService = new DocumentUploadService(
                props, excelParser, csvParser, pdfParser, ocrParser,
                mappingService, examRepo, historyRepo,
                validationService, storageService, historyService
        );
    }

    @Test
    void rejectsNonPdfUploadsInPdfOnlyMode() {
        MockMultipartFile csv = new MockMultipartFile("file", "seats.csv", "text/csv", "a,b\n1,2".getBytes(StandardCharsets.UTF_8));
        FileProcessingException ex = assertThrows(FileProcessingException.class,
                () -> uploadService.previewUpload(csv, null, "admin@college.in"));
        assertTrue(ex.getMessage().contains("Only PDF (.pdf) files are accepted"));
    }

    @Test
    void pdfUploadStoresPrivatelyImportsValidAndSupportsBothDeleteModes() throws Exception {
        byte[] pdf1 = createSeatingPdf(1, 3, "BATCH-ONE-EXAM", "CS101", "H1");
        MockMultipartFile f1 = new MockMultipartFile("file", "batch1.pdf", "application/pdf", pdf1);
        UploadPreviewResponse p1 = uploadService.previewUpload(f1, null, "admin@college.in");

        assertEquals(3, p1.getTotalRows());
        assertEquals(3, p1.getValidRows());
        assertNotNull(uploadService.loadOriginalPdf(p1.getUploadId()));

        UploadConfirmRequest c1 = new UploadConfirmRequest();
        c1.setPreviewToken(p1.getPreviewToken());
        c1.setRows(p1.getRows());
        UploadConfirmResponse r1 = uploadService.confirmImport(c1, "admin@college.in");
        assertEquals(3, r1.getInserted());
        assertEquals(3, records.size());

        // Second independent PDF batch
        byte[] pdf2 = createSeatingPdf(4, 2, "BATCH-TWO-EXAM", "CS102", "H2");
        MockMultipartFile f2 = new MockMultipartFile("file", "batch2.pdf", "application/pdf", pdf2);
        UploadPreviewResponse p2 = uploadService.previewUpload(f2, null, "admin@college.in");
        UploadConfirmRequest c2 = new UploadConfirmRequest();
        c2.setPreviewToken(p2.getPreviewToken());
        c2.setRows(p2.getRows());
        uploadService.confirmImport(c2, "admin@college.in");
        assertEquals(5, records.size());

        // Option A: Delete History ONLY -> batch1 records stay!
        uploadService.deleteHistory(p1.getUploadId(), false, "admin@college.in");
        assertEquals(5, records.size());

        // Option B: Delete History AND Associated Records -> ONLY batch2 records removed!
        uploadService.deleteHistory(p2.getUploadId(), true, "admin@college.in");
        assertEquals(3, records.size());
        assertTrue(records.stream().allMatch(r -> r.getUploadBatchId().equals(p1.getUploadId())));
    }

    @Test
    void enforcesEndTimeAfterStartTimeAndRequired14FieldRules() {
        UploadPreviewRowDto bad = new UploadPreviewRowDto();
        bad.setRowNumber(1);
        bad.setStudentName("");
        bad.setRegisterNo("23IT001");
        bad.setExamName("Sem");
        bad.setSubjectName("Java");
        bad.setSubjectCode("");
        bad.setExamDate("2027-01-15");
        bad.setSession("XX");
        bad.setStartTime("02:00 PM");
        bad.setEndTime("01:00 PM");
        bad.setHallNumber("H1");
        bad.setSeatNumber("");

        UploadPreviewResponse res = uploadService.revalidateRows(List.of(bad));
        assertEquals(1, res.getInvalidRows());
        assertFalse(res.getRows().get(0).isIncluded());
        List<String> msgs = res.getRows().get(0).getMessages();
        assertTrue(msgs.stream().anyMatch(m -> m.contains("Missing Student Name")));
        assertTrue(msgs.stream().anyMatch(m -> m.contains("Missing Subject Code")));
        assertTrue(msgs.stream().anyMatch(m -> m.contains("Invalid Session")));
        assertTrue(msgs.stream().anyMatch(m -> m.contains("End Time must be later than Start Time")));
        assertTrue(msgs.stream().anyMatch(m -> m.contains("Missing Seat Number")));
    }

    private byte[] createSeatingPdf(int startIdx, int count, String exam, String code, String hall) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(PDType1Font.HELVETICA, 9);
                cs.setLeading(14f);
                cs.newLineAtOffset(20, 760);
                cs.showText("Student Name | Register No | Exam Name | Subject Name | Subject Code | Exam Date | Session | Start Time | End Time | Hall No | Floor | Block | Seat No");
                cs.newLine();
                for (int i = 0; i < count; i++) {
                    int n = startIdx + i;
                    cs.showText(String.format(
                            "Student %d | 00IT%03d | %s | Java Programming | %s | 2027-01-15 | FN | 10:00 AM | 01:00 PM | %s | First | A | A%03d",
                            n, n, exam, code, hall, n
                    ));
                    cs.newLine();
                }
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}
