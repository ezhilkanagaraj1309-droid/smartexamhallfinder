package com.college.exam.service;

import com.college.exam.config.AppProperties;
import com.college.exam.dto.UploadConfirmRequest;
import com.college.exam.dto.UploadConfirmResponse;
import com.college.exam.dto.UploadHistoryDto;
import com.college.exam.dto.UploadPreviewResponse;
import com.college.exam.dto.UploadPreviewRowDto;
import com.college.exam.exception.FileProcessingException;
import com.college.exam.exception.ResourceNotFoundException;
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
import com.college.exam.util.FileValidationUtil;
import com.college.exam.util.NormalizationUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class DocumentUploadService {

    private static final Logger log = LoggerFactory.getLogger(DocumentUploadService.class);

    private static final Map<String, String> CORE_FIELD_LABELS = new LinkedHashMap<>();

    static {
        CORE_FIELD_LABELS.put(ColumnMappingService.STUDENT_NAME, "Student Name");
        CORE_FIELD_LABELS.put(ColumnMappingService.REGISTER_NO, "Register Number");
        CORE_FIELD_LABELS.put(ColumnMappingService.EXAM_NAME, "Examination Name");
        CORE_FIELD_LABELS.put(ColumnMappingService.SUBJECT_NAME, "Subject Name");
        CORE_FIELD_LABELS.put(ColumnMappingService.SUBJECT_CODE, "Subject Code");
        CORE_FIELD_LABELS.put(ColumnMappingService.EXAM_DATE, "Examination Date");
        CORE_FIELD_LABELS.put(ColumnMappingService.HALL_NUMBER, "Hall Number");
        CORE_FIELD_LABELS.put(ColumnMappingService.SEAT_NUMBER, "Seat Number");
    }

    private final AppProperties appProperties;
    private final ExcelDocumentParser excelParser;
    private final CsvDocumentParser csvParser;
    private final PdfDocumentParser pdfParser;
    private final OcrDocumentParser ocrParser;
    private final ColumnMappingService columnMappingService;
    private final ExamRecordRepository examRecordRepository;
    private final UploadHistoryRepository uploadHistoryRepository;
    private final CommonRecordValidationService validationService;
    private final PrivatePdfStorageService pdfStorageService;
    private final UploadHistoryService uploadHistoryService;

    private final Map<String, CachedPreview> previewCache = new ConcurrentHashMap<>();

    public DocumentUploadService(AppProperties appProperties,
                                 ExcelDocumentParser excelParser,
                                 CsvDocumentParser csvParser,
                                 PdfDocumentParser pdfParser,
                                 OcrDocumentParser ocrParser,
                                 ColumnMappingService columnMappingService,
                                 ExamRecordRepository examRecordRepository,
                                 UploadHistoryRepository uploadHistoryRepository,
                                 CommonRecordValidationService validationService,
                                 PrivatePdfStorageService pdfStorageService,
                                 UploadHistoryService uploadHistoryService) {
        this.appProperties = appProperties;
        this.excelParser = excelParser;
        this.csvParser = csvParser;
        this.pdfParser = pdfParser;
        this.ocrParser = ocrParser;
        this.columnMappingService = columnMappingService;
        this.examRecordRepository = examRecordRepository;
        this.uploadHistoryRepository = uploadHistoryRepository;
        this.validationService = validationService;
        this.pdfStorageService = pdfStorageService;
        this.uploadHistoryService = uploadHistoryService;
    }

    /**
     * Uploads and extracts a single PDF (or supported file if pdfOnly=false),
     * stores the PDF securely in private storage, persists an UploadHistory batch,
     * and saves the preview JSON so staff never lose extracted records.
     */
    public UploadPreviewResponse previewUpload(MultipartFile file, String sheetName, String adminEmail) {
        long maxBytes = appProperties.getUpload().getMaxFileSizeBytes();
        FileValidationUtil.SupportedFileType fileType = appProperties.getUpload().isPdfOnly()
                ? FileValidationUtil.validatePdfOnly(file, maxBytes)
                : FileValidationUtil.validate(file, maxBytes);

        String safeFileName = FileValidationUtil.sanitizeFilename(file.getOriginalFilename());
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new FileProcessingException("Unable to read uploaded file.");
        }

        String batchId = UUID.randomUUID().toString();
        String storedFileName = null;
        if (fileType == FileValidationUtil.SupportedFileType.PDF) {
            storedFileName = pdfStorageService.savePdf(bytes);
        }

        UploadHistory history = new UploadHistory();
        history.setId(batchId);
        history.setOriginalFileName(safeFileName);
        history.setStoredFileName(storedFileName);
        history.setFileType(fileType.getLabel().toUpperCase(Locale.ROOT));
        history.setFileSizeBytes(file.getSize());
        history.setUploadedBy(adminEmail);
        history.setUploadTimestamp(Instant.now());
        history.setStatus(UploadHistory.Status.PROCESSING);
        history.setExtractionStatus("PROCESSING");
        history.addAuditLog("UPLOADED", adminEmail, "Uploaded " + safeFileName + " (" + file.getSize() + " bytes)");
        uploadHistoryRepository.save(history);

        ParsedTableData parsed;
        try {
            parsed = parseByType(bytes, fileType, sheetName);
        } catch (RuntimeException ex) {
            history.setStatus(UploadHistory.Status.FAILED);
            history.setExtractionStatus("FAILED");
            history.setNotes(ex.getMessage());
            history.setErrors(List.of(ex.getMessage() != null ? ex.getMessage() : "PDF extraction failed."));
            history.addAuditLog("EXTRACTION_FAILED", adminEmail, String.valueOf(ex.getMessage()));
            uploadHistoryRepository.save(history);
            throw ex;
        }

        Map<String, Integer> detectedMapping = columnMappingService.detectMapping(parsed.getHeaders());
        CachedPreview cached = new CachedPreview(
                batchId,
                adminEmail,
                safeFileName,
                storedFileName,
                fileType,
                file.getSize(),
                bytes,
                parsed,
                Instant.now()
        );
        previewCache.put(batchId, cached);

        UploadPreviewResponse preview = buildPreviewResponse(cached, detectedMapping);

        history.setPageCount(parsed.getPageCount());
        history.setTotalExtractedRecords(preview.getTotalRows());
        history.setValidRecords(preview.getValidRows());
        history.setInvalidRecords(preview.getInvalidRows());
        history.setDuplicateRecords(preview.getDuplicateRows());
        history.setExtractionStatus(preview.getTotalRows() > 0 ? "EXTRACTED" : "NO_RECORDS_FOUND");
        history.setStatus(UploadHistory.Status.UPLOADED);
        history.setNotes("Extracted " + preview.getTotalRows() + " record(s) from " + Math.max(1, parsed.getPageCount()) + " page(s). Awaiting administrator confirmation.");
        history.addAuditLog("EXTRACTED", adminEmail, "Extracted " + preview.getTotalRows() + " rows (valid=" + preview.getValidRows() + ", invalid=" + preview.getInvalidRows() + ", duplicates=" + preview.getDuplicateRows() + ")");
        uploadHistoryRepository.save(history);

        pdfStorageService.savePendingBatch(batchId, preview);
        return preview;
    }

    /**
     * Supports uploading multiple PDF files safely into separate preview batches.
     */
    public List<UploadPreviewResponse> previewMultiplePdfs(MultipartFile[] files, String adminEmail) {
        if (files == null || files.length == 0) {
            throw new FileProcessingException("Please select at least one PDF file to upload.");
        }
        List<UploadPreviewResponse> results = new ArrayList<>();
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            results.add(previewUpload(file, null, adminEmail));
        }
        if (results.isEmpty()) {
            throw new FileProcessingException("No non-empty PDF files were provided.");
        }
        return results;
    }

    /**
     * Allows authorized staff to resume reviewing an extracted PDF batch even after navigating away.
     */
    public UploadPreviewResponse resumePreview(String uploadId, String adminEmail) {
        UploadPreviewResponse persisted = pdfStorageService.loadPendingBatch(uploadId);
        if (persisted != null) {
            return revalidateWithMetadata(persisted);
        }
        UploadHistory history = uploadHistoryRepository.findById(uploadId)
                .orElseThrow(() -> new ResourceNotFoundException("Upload batch not found."));
        if (history.getStoredFileName() != null && pdfStorageService.existsPdf(history.getStoredFileName())) {
            byte[] bytes = pdfStorageService.readPdf(history.getStoredFileName());
            ParsedTableData parsed = pdfParser.parse(bytes, appProperties.getUpload().getMaxRowsPerFile());
            Map<String, Integer> mapping = columnMappingService.detectMapping(parsed.getHeaders());
            CachedPreview cached = new CachedPreview(
                    history.getId(), adminEmail, history.getOriginalFileName(), history.getStoredFileName(),
                    FileValidationUtil.SupportedFileType.PDF, history.getFileSizeBytes(), bytes, parsed, Instant.now()
            );
            previewCache.put(history.getId(), cached);
            UploadPreviewResponse preview = buildPreviewResponse(cached, mapping);
            pdfStorageService.savePendingBatch(history.getId(), preview);
            return preview;
        }
        throw new ResourceNotFoundException("Extracted preview is no longer available for this batch.");
    }

    public List<UploadHistoryDto> getPendingBatches() {
        return uploadHistoryRepository
                .findByStatusInAndDeletedFalseOrderByUploadTimestampDesc(List.of(UploadHistory.Status.UPLOADED))
                .stream()
                .map(uploadHistoryService::toDto)
                .toList();
    }

    public UploadPreviewResponse remapPreview(String previewToken,
                                              String sheetName,
                                              Map<String, Integer> customMapping,
                                              String adminEmail) {
        CachedPreview cached = previewCache.get(previewToken);
        if (cached == null) {
            UploadHistory history = uploadHistoryRepository.findById(previewToken).orElse(null);
            if (history != null && history.getStoredFileName() != null && pdfStorageService.existsPdf(history.getStoredFileName())) {
                byte[] bytes = pdfStorageService.readPdf(history.getStoredFileName());
                ParsedTableData parsed = pdfParser.parse(bytes, appProperties.getUpload().getMaxRowsPerFile());
                cached = new CachedPreview(
                        history.getId(), adminEmail, history.getOriginalFileName(), history.getStoredFileName(),
                        FileValidationUtil.SupportedFileType.PDF, history.getFileSizeBytes(), bytes, parsed, Instant.now()
                );
                previewCache.put(previewToken, cached);
            }
        }
        if (cached == null || !cached.ownerEmail().equalsIgnoreCase(adminEmail)) {
            throw new FileProcessingException("Preview session expired or not found. Please upload the file again.");
        }

        ParsedTableData parsed = cached.parsed();
        Map<String, Integer> mapping = customMapping;

        if (sheetName != null && !sheetName.isBlank()
                && !sheetName.equals(parsed.getSelectedSheet())
                && (cached.fileType() == FileValidationUtil.SupportedFileType.XLSX
                || cached.fileType() == FileValidationUtil.SupportedFileType.XLS)) {
            parsed = excelParser.parse(cached.rawBytes(), sheetName, appProperties.getUpload().getMaxRowsPerFile());
            mapping = columnMappingService.detectMapping(parsed.getHeaders());
            cached = new CachedPreview(
                    cached.token(), cached.ownerEmail(), cached.originalFileName(), cached.storedFileName(),
                    cached.fileType(), cached.fileSizeBytes(), cached.rawBytes(),
                    parsed, Instant.now()
            );
            previewCache.put(previewToken, cached);
        }

        if (mapping == null) {
            mapping = columnMappingService.detectMapping(parsed.getHeaders());
        } else {
            Map<String, Integer> sanitizedMapping = new LinkedHashMap<>();
            for (Map.Entry<String, Integer> entry : mapping.entrySet()) {
                if (ColumnMappingService.ALL_FIELDS.contains(entry.getKey())
                        && entry.getValue() != null
                        && entry.getValue() >= 0
                        && entry.getValue() < parsed.getHeaders().size()) {
                    sanitizedMapping.put(entry.getKey(), entry.getValue());
                }
            }
            mapping = sanitizedMapping;
        }

        UploadPreviewResponse preview = buildPreviewResponse(cached, mapping);
        pdfStorageService.savePendingBatch(previewToken, preview);
        return preview;
    }

    /**
     * Re-validates edited preview rows through CommonRecordValidationService against MongoDB.
     */
    public UploadPreviewResponse revalidateRows(List<UploadPreviewRowDto> rows) {
        if (rows == null) {
            throw new FileProcessingException("No rows provided for validation.");
        }
        Map<String, Integer> firstSeenKeys = new HashMap<>();
        int validCount = 0;
        int warningCount = 0;
        int invalidCount = 0;
        int duplicateCount = 0;
        List<UploadPreviewRowDto> validated = new ArrayList<>(rows.size());

        for (int i = 0; i < rows.size(); i++) {
            UploadPreviewRowDto input = rows.get(i);
            UploadPreviewRowDto dto = copyRow(input, i + 1);

            boolean wasInvalid = input.getStatus() == UploadPreviewRowDto.ValidationStatus.INVALID;
            boolean wasIncluded = input.isIncluded();

            var outcome = validationService.validatePreviewRow(
                    dto, firstSeenKeys, appProperties.getOcr().getMinConfidence(), true
            );

            if (outcome == CommonRecordValidationService.ValidationOutcome.INVALID) {
                dto.setIncluded(false);
                invalidCount++;
            } else {
                dto.setIncluded(wasInvalid || wasIncluded);
                switch (outcome) {
                    case VALID -> validCount++;
                    case WARNING -> warningCount++;
                    case DUPLICATE -> duplicateCount++;
                    default -> {
                    }
                }
            }
            validated.add(dto);
        }

        UploadPreviewResponse response = new UploadPreviewResponse();
        response.setRows(validated);
        response.setTotalRows(validated.size());
        response.setValidRows(validCount);
        response.setWarningRows(warningCount);
        response.setInvalidRows(invalidCount);
        response.setDuplicateRows(duplicateCount);
        response.setWarnings(List.of());
        return response;
    }

    public void cancelPreview(String previewToken, String adminEmail, boolean recordHistory) {
        CachedPreview cached = previewCache.remove(previewToken);
        pdfStorageService.deletePendingBatch(previewToken);

        UploadHistory history = previewToken != null ? uploadHistoryRepository.findById(previewToken).orElse(null) : null;
        if (history != null) {
            history.setStatus(UploadHistory.Status.CANCELLED);
            history.setExtractionStatus("CANCELLED");
            history.setNotes("Upload cancelled by administrator during preview. No student records were imported.");
            history.addAuditLog("CANCELLED", adminEmail, "Preview cancelled; no records saved.");
            uploadHistoryRepository.save(history);
        } else if (cached != null && recordHistory && cached.ownerEmail().equalsIgnoreCase(adminEmail)) {
            UploadHistory entry = new UploadHistory();
            entry.setId(cached.token());
            entry.setOriginalFileName(cached.originalFileName());
            entry.setStoredFileName(cached.storedFileName());
            entry.setFileType(cached.fileType().getLabel().toUpperCase(Locale.ROOT));
            entry.setFileSizeBytes(cached.fileSizeBytes());
            entry.setUploadedBy(adminEmail);
            entry.setUploadTimestamp(Instant.now());
            entry.setTotalExtractedRecords(cached.parsed().getRows().size());
            entry.setStatus(UploadHistory.Status.CANCELLED);
            entry.setNotes("Upload cancelled by administrator during preview.");
            entry.addAuditLog("CANCELLED", adminEmail, "Preview cancelled.");
            uploadHistoryRepository.save(entry);
        }
    }

    public UploadConfirmResponse confirmImport(UploadConfirmRequest request, String adminEmail) {
        String batchId = request.getPreviewToken() != null && !request.getPreviewToken().isBlank()
                ? request.getPreviewToken()
                : UUID.randomUUID().toString();

        CachedPreview cached = previewCache.remove(batchId);
        pdfStorageService.deletePendingBatch(batchId);

        UploadHistory history = uploadHistoryRepository.findById(batchId).orElseGet(() -> {
            UploadHistory h = new UploadHistory();
            h.setId(batchId);
            h.setOriginalFileName(cached != null
                    ? cached.originalFileName()
                    : FileValidationUtil.sanitizeFilename(request.getOriginalFileName()));
            h.setStoredFileName(cached != null ? cached.storedFileName() : null);
            h.setFileType(cached != null
                    ? cached.fileType().getLabel().toUpperCase(Locale.ROOT)
                    : (request.getFileType() != null ? request.getFileType().toUpperCase(Locale.ROOT) : "PDF"));
            h.setFileSizeBytes(cached != null ? cached.fileSizeBytes() : Math.max(0L, request.getFileSizeBytes()));
            h.setUploadedBy(adminEmail);
            h.setUploadTimestamp(Instant.now());
            return h;
        });

        String defaultStrategy = "UPDATE".equalsIgnoreCase(request.getDefaultDuplicateStrategy()) ? "UPDATE" : "SKIP";

        int selectedSubmitted = 0;
        int inserted = 0;
        int updated = 0;
        int skipped = 0;
        int failed = 0;
        int duplicates = 0;
        int validCount = 0;
        int invalidCount = 0;
        List<String> errors = new ArrayList<>();
        Set<String> seenKeysInBatch = new HashSet<>();

        List<UploadPreviewRowDto> rows = request.getRows();
        Instant now = Instant.now();

        for (int i = 0; i < rows.size(); i++) {
            UploadPreviewRowDto input = rows.get(i);
            int displayRow = input.getRowNumber() > 0 ? input.getRowNumber() : (i + 1);

            if (!input.isIncluded()) {
                skipped++;
                continue;
            }
            selectedSubmitted++;

            UploadPreviewRowDto dto = copyRow(input, displayRow);
            var outcome = validationService.validatePreviewRow(
                    dto, null, appProperties.getOcr().getMinConfidence(), true
            );

            if (outcome == CommonRecordValidationService.ValidationOutcome.INVALID) {
                invalidCount++;
                failed++;
                addBoundedError(errors, "Row " + displayRow + ": " + String.join("; ", dto.getMessages()));
                continue;
            }

            String regNorm = NormalizationUtil.normalizeRegisterNo(dto.getRegisterNo());
            String examName = dto.getExamName();
            String subjectCode = dto.getSubjectCode();
            LocalDate examDate = DateTimeParserUtil.parseDate(dto.getExamDate());
            String isoDate = DateTimeParserUtil.formatIso(examDate);
            String businessKey = validationService.buildBusinessKey(regNorm, examName, subjectCode, isoDate, dto.getSession());

            if (!seenKeysInBatch.add(businessKey)) {
                duplicates++;
                skipped++;
                addBoundedError(errors, "Row " + displayRow + ": Duplicate inside batch skipped (" + regNorm + " / " + examName + " / " + subjectCode + ").");
                continue;
            }

            validCount++;
            Optional<ExamRecord> conflictOpt = validationService.findDatabaseConflict(
                    regNorm, examName, subjectCode, examDate, dto.getSession(), null
            );

            if (conflictOpt.isPresent()) {
                duplicates++;
                boolean shouldUpdate = input.getDuplicateAction() == UploadPreviewRowDto.DuplicateAction.UPDATE
                        || (input.getDuplicateAction() == null && "UPDATE".equals(defaultStrategy));
                if (shouldUpdate) {
                    ExamRecord existing = conflictOpt.get();
                    applyFields(existing, dto, examDate, batchId, adminEmail, now, false);
                    try {
                        examRecordRepository.save(existing);
                        updated++;
                        history.addAuditLog("REPLACED_DUPLICATE", adminEmail,
                                "Replaced existing record " + existing.getId() + " for " + regNorm);
                    } catch (RuntimeException ex) {
                        failed++;
                        addBoundedError(errors, "Row " + displayRow + ": Failed to replace existing record for " + regNorm + ".");
                    }
                } else {
                    skipped++;
                    addBoundedError(errors, "Row " + displayRow + ": Existing duplicate skipped (" + regNorm + " / " + examName + " / " + isoDate + ").");
                }
                continue;
            }

            ExamRecord newRecord = new ExamRecord();
            applyFields(newRecord, dto, examDate, batchId, adminEmail, now, true);

            try {
                examRecordRepository.save(newRecord);
                inserted++;
            } catch (DuplicateKeyException ex) {
                duplicates++;
                skipped++;
                addBoundedError(errors, "Row " + displayRow + ": Record already exists in database (" + regNorm + ").");
            } catch (RuntimeException ex) {
                log.error("Failed to save row {} in batch {}", displayRow, batchId, ex);
                failed++;
                addBoundedError(errors, "Row " + displayRow + ": Database write failed for " + regNorm + ".");
            }
        }

        int totalSucceeded = inserted + updated;
        UploadHistory.Status status;
        if (totalSucceeded == 0 && failed > 0) {
            status = UploadHistory.Status.FAILED;
        } else if (failed > 0) {
            status = UploadHistory.Status.COMPLETED_WITH_ERRORS;
        } else if (totalSucceeded == 0) {
            status = UploadHistory.Status.COMPLETED_WITH_ERRORS;
        } else {
            status = UploadHistory.Status.COMPLETED;
        }

        history.setTotalExtractedRecords(rows.size());
        history.setValidRecords(validCount);
        history.setInvalidRecords(invalidCount);
        history.setSuccessfulRecords(inserted);
        history.setUpdatedRecords(updated);
        history.setSkippedRecords(skipped);
        history.setFailedRecords(failed);
        history.setDuplicateRecords(duplicates);
        history.setExtractionStatus("COMPLETED");
        history.setStatus(status);
        history.setErrors(errors);
        history.setNotes(buildSummaryMessage(selectedSubmitted, inserted, updated, skipped, failed));
        history.addAuditLog("IMPORT_CONFIRMED", adminEmail, history.getNotes());

        UploadHistory savedHistory = uploadHistoryRepository.save(history);

        UploadConfirmResponse response = new UploadConfirmResponse();
        response.setUploadId(savedHistory.getId());
        response.setStatus(status.name());
        response.setTotalSubmitted(rows.size());
        response.setSelectedSubmitted(selectedSubmitted);
        response.setInserted(inserted);
        response.setUpdated(updated);
        response.setSkipped(skipped);
        response.setFailed(failed);
        response.setDuplicates(duplicates);
        response.setErrors(errors);
        response.setMessage(savedHistory.getNotes());
        return response;
    }

    /**
     * Securely streams the original uploaded PDF for authorized administrators only.
     */
    public PdfFileResource loadOriginalPdf(String uploadId) {
        UploadHistory history = uploadHistoryRepository.findById(uploadId)
                .orElseThrow(() -> new ResourceNotFoundException("History entry not found."));
        if (history.getStoredFileName() == null || history.getStoredFileName().isBlank()) {
            throw new ResourceNotFoundException("No stored PDF file is attached to this history entry.");
        }
        byte[] content = pdfStorageService.readPdf(history.getStoredFileName());
        return new PdfFileResource(history.getOriginalFileName(), content);
    }

    /**
     * Two explicit deletion modes:
     * - deleteRecords = false: deletes ONLY the history entry; keeps student exam_records intact!
     * - deleteRecords = true: deletes ONLY exam_records belonging to this uploadBatchId,
     *   removes unreferenced stored PDF, and marks history deleted with audit record.
     */
    public Map<String, Object> deleteHistory(String uploadId, boolean deleteRecords, String adminEmail) {
        UploadHistory history = uploadHistoryRepository.findById(uploadId)
                .orElseThrow(() -> new ResourceNotFoundException("History entry not found."));

        previewCache.remove(uploadId);
        pdfStorageService.deletePendingBatch(uploadId);

        long deletedRecordsCount = 0;
        if (deleteRecords) {
            deletedRecordsCount = examRecordRepository.deleteByUploadBatchId(uploadId);
            pdfStorageService.deletePdfIfUnreferenced(history.getStoredFileName(), uploadId);
            history.setStoredFileName(null);
            history.setStatus(UploadHistory.Status.DELETED);
            history.setDeleted(true);
            history.setNotes("History entry, private PDF, and " + deletedRecordsCount + " associated student record(s) permanently deleted.");
            history.addAuditLog("DELETE_HISTORY_AND_RECORDS", adminEmail,
                    "Deleted " + deletedRecordsCount + " student record(s) for batch " + uploadId);
            uploadHistoryRepository.save(history);
        } else {
            history.setStatus(UploadHistory.Status.DELETED);
            history.setDeleted(true);
            history.setNotes("History entry deleted only. Associated student examination records were preserved.");
            history.addAuditLog("DELETE_HISTORY_ONLY", adminEmail,
                    "Removed history entry only; student exam_records preserved.");
            uploadHistoryRepository.save(history);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("uploadId", uploadId);
        result.put("deletedRecords", deleteRecords);
        result.put("deletedRecordsCount", deletedRecordsCount);
        result.put("message", deleteRecords
                ? "History entry and " + deletedRecordsCount + " associated student record(s) permanently deleted."
                : "History entry deleted. Imported student examination records were preserved.");
        return result;
    }

    private void applyFields(ExamRecord target,
                             UploadPreviewRowDto dto,
                             LocalDate examDate,
                             String batchId,
                             String adminEmail,
                             Instant now,
                             boolean isCreate) {
        String regNorm = NormalizationUtil.normalizeRegisterNo(dto.getRegisterNo());
        String examName = dto.getExamName();
        String subjectCode = dto.getSubjectCode();

        target.setRegisterNo(regNorm);
        target.setRegisterNoNormalized(regNorm);
        target.setStudentName(dto.getStudentName());
        target.setExamName(examName);
        target.setExamNameNormalized(NormalizationUtil.normalizeExamName(examName));
        target.setSubjectName(dto.getSubjectName());
        target.setSubjectCode(subjectCode);
        target.setSubjectCodeNormalized(subjectCode != null ? subjectCode.trim().toUpperCase(Locale.ROOT) : "");
        target.setExamDate(examDate);
        target.setExamDay(dto.getExamDay() != null ? dto.getExamDay() : DateTimeParserUtil.deriveDayOfWeek(examDate));
        target.setSession(dto.getSession());
        target.setStartTime(dto.getStartTime());
        target.setEndTime(dto.getEndTime());
        target.setHallNumber(dto.getHallNumber());
        target.setBlock(dto.getBlock());
        target.setFloor(dto.getFloor());
        target.setSeatNumber(dto.getSeatNumber());
        target.setRowNumber(dto.getSeatingRowNumber());
        target.setUploadBatchId(batchId);
        target.setUpdatedAt(now);
        target.setUpdatedBy(adminEmail);
        if (isCreate) {
            target.setCreatedAt(now);
            target.setCreatedBy(adminEmail);
        }
    }

    private ParsedTableData parseByType(byte[] bytes, FileValidationUtil.SupportedFileType fileType, String sheetName) {
        int maxRows = appProperties.getUpload().getMaxRowsPerFile();
        return switch (fileType) {
            case XLSX, XLS -> excelParser.parse(bytes, sheetName, maxRows);
            case CSV -> csvParser.parse(bytes, maxRows);
            case PDF -> pdfParser.parse(bytes, maxRows);
            case IMAGE -> ocrParser.parseImageBytes(bytes, maxRows);
        };
    }

    private UploadPreviewResponse buildPreviewResponse(CachedPreview cached, Map<String, Integer> mapping) {
        ParsedTableData parsed = cached.parsed();
        Map<String, String> meta = parsed.getContextualMetadata();
        List<UploadPreviewRowDto> previewRows = new ArrayList<>();
        List<String> warnings = new ArrayList<>(parsed.getWarnings());

        List<String> missingCoreFields = new ArrayList<>();
        for (Map.Entry<String, String> entry : CORE_FIELD_LABELS.entrySet()) {
            String key = entry.getKey();
            boolean mapped = mapping.containsKey(key);
            boolean inMeta = meta != null && meta.containsKey(key);
            if (!mapped && !inMeta) {
                missingCoreFields.add(entry.getValue());
            }
        }
        boolean mappingUncertain = !missingCoreFields.isEmpty();
        if (mappingUncertain) {
            warnings.add("Automatic column mapping could not detect: " + String.join(", ", missingCoreFields) +
                    ". Use Column Mapping below to assign source columns or edit cells before importing.");
        }

        Map<String, Integer> firstSeenKeys = new HashMap<>();
        int validCount = 0;
        int warningCount = 0;
        int invalidCount = 0;
        int duplicateCount = 0;

        for (int i = 0; i < parsed.getRows().size(); i++) {
            List<String> rawRow = parsed.getRows().get(i);
            UploadPreviewRowDto dto = new UploadPreviewRowDto();
            dto.setRowNumber(i + 1);
            if (i < parsed.getRowConfidences().size()) {
                dto.setOcrConfidence(parsed.getRowConfidences().get(i));
            }

            String startTime = getMappedValue(rawRow, mapping, ColumnMappingService.START_TIME, null);
            String endTime = getMappedValue(rawRow, mapping, ColumnMappingService.END_TIME, null);
            String timeRange = getMappedValue(rawRow, mapping, ColumnMappingService.TIME_RANGE, meta.get(ColumnMappingService.TIME_RANGE));
            if ((startTime == null || startTime.isBlank()) && timeRange != null && !timeRange.isBlank()) {
                String[] split = DateTimeParserUtil.splitTimeRange(timeRange);
                startTime = split[0];
                if (endTime == null || endTime.isBlank()) {
                    endTime = split[1];
                }
            }

            dto.setRegisterNo(getMappedValue(rawRow, mapping, ColumnMappingService.REGISTER_NO, null));
            dto.setStudentName(getMappedValue(rawRow, mapping, ColumnMappingService.STUDENT_NAME, null));
            dto.setExamName(getMappedValue(rawRow, mapping, ColumnMappingService.EXAM_NAME, meta.get(ColumnMappingService.EXAM_NAME)));
            dto.setSubjectName(getMappedValue(rawRow, mapping, ColumnMappingService.SUBJECT_NAME, null));
            dto.setSubjectCode(getMappedValue(rawRow, mapping, ColumnMappingService.SUBJECT_CODE, null));
            dto.setExamDate(getMappedValue(rawRow, mapping, ColumnMappingService.EXAM_DATE, meta.get(ColumnMappingService.EXAM_DATE)));
            dto.setExamDay(getMappedValue(rawRow, mapping, ColumnMappingService.EXAM_DAY, null));
            dto.setSession(getMappedValue(rawRow, mapping, ColumnMappingService.SESSION, null));
            dto.setStartTime(startTime);
            dto.setEndTime(endTime);
            dto.setHallNumber(getMappedValue(rawRow, mapping, ColumnMappingService.HALL_NUMBER, meta.get(ColumnMappingService.HALL_NUMBER)));
            dto.setBlock(getMappedValue(rawRow, mapping, ColumnMappingService.BLOCK, meta.get(ColumnMappingService.BLOCK)));
            dto.setFloor(getMappedValue(rawRow, mapping, ColumnMappingService.FLOOR, meta.get(ColumnMappingService.FLOOR)));
            dto.setSeatNumber(getMappedValue(rawRow, mapping, ColumnMappingService.SEAT_NUMBER, null));
            dto.setSeatingRowNumber(getMappedValue(rawRow, mapping, ColumnMappingService.ROW_NUMBER, null));

            var outcome = validationService.validatePreviewRow(
                    dto, firstSeenKeys, appProperties.getOcr().getMinConfidence(), false
            );
            switch (outcome) {
                case VALID -> validCount++;
                case WARNING -> warningCount++;
                case INVALID -> invalidCount++;
                case DUPLICATE -> duplicateCount++;
            }
            previewRows.add(dto);
        }

        UploadPreviewResponse response = new UploadPreviewResponse();
        response.setPreviewToken(cached.token());
        response.setUploadId(cached.token());
        response.setOriginalFileName(cached.originalFileName());
        response.setFileType(cached.fileType().getLabel().toUpperCase(Locale.ROOT));
        response.setFileSizeBytes(cached.fileSizeBytes());
        response.setPageCount(parsed.getPageCount());
        response.setAvailableSheets(parsed.getAvailableSheets());
        response.setSelectedSheet(parsed.getSelectedSheet());
        response.setDetectedHeaders(parsed.getHeaders());
        response.setColumnMapping(mapping);
        response.setMappingUncertain(mappingUncertain);
        response.setMissingCoreFields(missingCoreFields);
        response.setRows(previewRows);
        response.setTotalRows(previewRows.size());
        response.setValidRows(validCount);
        response.setWarningRows(warningCount);
        response.setInvalidRows(invalidCount);
        response.setDuplicateRows(duplicateCount);
        response.setOcrUsed(parsed.isOcrUsed());
        response.setAverageOcrConfidence(parsed.getAverageOcrConfidence());
        response.setRawExtractedText(parsed.getRawExtractedText());
        response.setWarnings(warnings);
        return response;
    }

    private UploadPreviewResponse revalidateWithMetadata(UploadPreviewResponse base) {
        UploadPreviewResponse revalidated = revalidateRows(base.getRows());
        base.setRows(revalidated.getRows());
        base.setTotalRows(revalidated.getTotalRows());
        base.setValidRows(revalidated.getValidRows());
        base.setWarningRows(revalidated.getWarningRows());
        base.setInvalidRows(revalidated.getInvalidRows());
        base.setDuplicateRows(revalidated.getDuplicateRows());
        return base;
    }

    private UploadPreviewRowDto copyRow(UploadPreviewRowDto src, int fallbackRowNo) {
        UploadPreviewRowDto dst = new UploadPreviewRowDto();
        dst.setRowNumber(src.getRowNumber() > 0 ? src.getRowNumber() : fallbackRowNo);
        dst.setRegisterNo(src.getRegisterNo());
        dst.setStudentName(src.getStudentName());
        dst.setExamName(src.getExamName());
        dst.setSubjectName(src.getSubjectName());
        dst.setSubjectCode(src.getSubjectCode());
        dst.setExamDate(src.getExamDate());
        dst.setExamDay(src.getExamDay());
        dst.setSession(src.getSession());
        dst.setStartTime(src.getStartTime());
        dst.setEndTime(src.getEndTime());
        dst.setHallNumber(src.getHallNumber());
        dst.setBlock(src.getBlock());
        dst.setFloor(src.getFloor());
        dst.setSeatNumber(src.getSeatNumber());
        dst.setSeatingRowNumber(src.getSeatingRowNumber());
        dst.setOcrConfidence(src.getOcrConfidence());
        dst.setDuplicateAction(src.getDuplicateAction() != null
                ? src.getDuplicateAction()
                : UploadPreviewRowDto.DuplicateAction.SKIP);
        dst.setIncluded(src.isIncluded());
        return dst;
    }

    private String getMappedValue(List<String> row, Map<String, Integer> mapping, String field, String fallback) {
        Integer idx = mapping.get(field);
        if (idx != null && idx >= 0 && idx < row.size()) {
            String value = row.get(idx);
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return fallback;
    }

    private String buildSummaryMessage(int selected, int inserted, int updated, int skipped, int failed) {
        return String.format(
                "Import finished (%d selected): %d inserted, %d updated, %d skipped, %d failed.",
                selected, inserted, updated, skipped, failed
        );
    }

    private void addBoundedError(List<String> errors, String msg) {
        if (errors.size() < 50) {
            errors.add(msg);
        }
    }

    public record PdfFileResource(String originalFileName, byte[] content) {
    }

    private record CachedPreview(
            String token,
            String ownerEmail,
            String originalFileName,
            String storedFileName,
            FileValidationUtil.SupportedFileType fileType,
            long fileSizeBytes,
            byte[] rawBytes,
            ParsedTableData parsed,
            Instant createdAt
    ) {
    }
}
