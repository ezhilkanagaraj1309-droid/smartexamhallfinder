package com.college.exam.service;

import com.college.exam.dto.ExamRecordDto;
import com.college.exam.dto.ExamRecordUpdateRequest;
import com.college.exam.dto.PagedResponse;
import com.college.exam.exception.ApiException;
import com.college.exam.exception.DuplicateRecordException;
import com.college.exam.exception.ResourceNotFoundException;
import com.college.exam.model.ExamRecord;
import com.college.exam.repository.ExamRecordRepository;
import com.college.exam.repository.UploadHistoryRepository;
import com.college.exam.util.DateTimeParserUtil;
import com.college.exam.util.NormalizationUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
public class ExamRecordService {

    private static final Logger log = LoggerFactory.getLogger(ExamRecordService.class);

    private final ExamRecordRepository examRecordRepository;
    private final UploadHistoryRepository uploadHistoryRepository;
    private final CommonRecordValidationService validationService;
    private final MongoTemplate mongoTemplate;

    public ExamRecordService(ExamRecordRepository examRecordRepository,
                             UploadHistoryRepository uploadHistoryRepository,
                             CommonRecordValidationService validationService,
                             MongoTemplate mongoTemplate) {
        this.examRecordRepository = examRecordRepository;
        this.uploadHistoryRepository = uploadHistoryRepository;
        this.validationService = validationService;
        this.mongoTemplate = mongoTemplate;
    }

    public PagedResponse<ExamRecordDto> searchRecords(String registerNo,
                                                      String studentName,
                                                      String examName,
                                                      String subject,
                                                      String examDate,
                                                      String hallNumber,
                                                      String block,
                                                      String uploadBatchId,
                                                      int page,
                                                      int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);

        List<Criteria> criteriaList = new ArrayList<>();

        if (registerNo != null && !registerNo.isBlank()) {
            String escaped = NormalizationUtil.escapeRegex(registerNo.trim().toUpperCase(Locale.ROOT));
            criteriaList.add(Criteria.where("registerNoNormalized").regex(escaped, "i"));
        }
        if (studentName != null && !studentName.isBlank()) {
            String escaped = NormalizationUtil.escapeRegex(studentName.trim());
            criteriaList.add(Criteria.where("studentName").regex(escaped, "i"));
        }
        if (examName != null && !examName.isBlank()) {
            String escaped = NormalizationUtil.escapeRegex(examName.trim());
            criteriaList.add(Criteria.where("examName").regex(escaped, "i"));
        }
        if (subject != null && !subject.isBlank()) {
            String escaped = NormalizationUtil.escapeRegex(subject.trim());
            criteriaList.add(new Criteria().orOperator(
                    Criteria.where("subjectName").regex(escaped, "i"),
                    Criteria.where("subjectCode").regex(escaped, "i")
            ));
        }
        if (examDate != null && !examDate.isBlank()) {
            LocalDate parsedDate = DateTimeParserUtil.parseDate(examDate);
            if (parsedDate == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE",
                        "Invalid examination date filter format. Use YYYY-MM-DD.");
            }
            criteriaList.add(Criteria.where("examDate").is(parsedDate));
        }
        if (hallNumber != null && !hallNumber.isBlank()) {
            String escaped = NormalizationUtil.escapeRegex(hallNumber.trim());
            criteriaList.add(Criteria.where("hallNumber").regex(escaped, "i"));
        }
        if (block != null && !block.isBlank()) {
            String escaped = NormalizationUtil.escapeRegex(block.trim());
            criteriaList.add(Criteria.where("block").regex(escaped, "i"));
        }
        if (uploadBatchId != null && !uploadBatchId.isBlank()) {
            criteriaList.add(Criteria.where("uploadBatchId").is(uploadBatchId.trim()));
        }

        Query query = new Query();
        if (!criteriaList.isEmpty()) {
            query.addCriteria(new Criteria().andOperator(criteriaList.toArray(new Criteria[0])));
        }

        long total = mongoTemplate.count(query, ExamRecord.class);
        query.with(PageRequest.of(safePage, safeSize,
                Sort.by(Sort.Order.asc("examDate"), Sort.Order.asc("registerNoNormalized"))));

        List<ExamRecord> records = mongoTemplate.find(query, ExamRecord.class);
        List<ExamRecordDto> content = records.stream().map(this::toDto).toList();
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);

        return new PagedResponse<>(content, safePage, safeSize, total, totalPages);
    }

    public ExamRecordDto getById(String id) {
        ExamRecord record = examRecordRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Examination seating record not found."));
        return toDto(record);
    }

    public ExamRecordDto update(String id, ExamRecordUpdateRequest request) {
        return update(id, request, "admin");
    }

    public ExamRecordDto update(String id, ExamRecordUpdateRequest request, String adminEmail) {
        ExamRecord record = examRecordRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Examination seating record not found."));

        String regNorm = NormalizationUtil.normalizeRegisterNo(request.getRegisterNo());
        if (!NormalizationUtil.isValidRegisterNo(regNorm)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REGISTER_NO",
                    "Please enter a valid registration number.");
        }

        String examName = NormalizationUtil.cleanText(request.getExamName());
        String examNorm = NormalizationUtil.normalizeExamName(examName);
        String subjectCode = NormalizationUtil.cleanText(request.getSubjectCode());
        LocalDate examDate = DateTimeParserUtil.parseDate(request.getExamDate());
        if (examDate == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE",
                    "Please provide a valid examination date (e.g. YYYY-MM-DD or DD/MM/YYYY).");
        }

        String session = null;
        String rawSession = NormalizationUtil.cleanText(request.getSession());
        if (rawSession != null) {
            String upper = rawSession.toUpperCase(Locale.ROOT);
            if (upper.equals("FN") || upper.startsWith("FN ") || upper.equals("FORENOON") || upper.startsWith("FN–") || upper.startsWith("FN-")) {
                session = "FN";
            } else if (upper.equals("AN") || upper.startsWith("AN ") || upper.equals("AFTERNOON") || upper.startsWith("AN–") || upper.startsWith("AN-")) {
                session = "AN";
            } else {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SESSION",
                        "Session must be FN or AN.");
            }
        }

        Optional<ExamRecord> duplicate = validationService.findDatabaseConflict(
                regNorm, examName, subjectCode, examDate, session, id
        );
        if (duplicate.isPresent()) {
            throw new DuplicateRecordException(
                    "Another record already exists for registration number '" + regNorm +
                            "', exam '" + examName + "' on " + DateTimeParserUtil.formatIso(examDate) + "."
            );
        }

        String examDay = DateTimeParserUtil.deriveDayOfWeek(examDate);

        record.setRegisterNo(regNorm);
        record.setRegisterNoNormalized(regNorm);
        record.setStudentName(NormalizationUtil.cleanText(request.getStudentName()));
        record.setExamName(examName);
        record.setSubjectName(NormalizationUtil.cleanText(request.getSubjectName()));
        record.setSubjectCode(subjectCode);
        record.setSubjectCodeNormalized(subjectCode != null ? subjectCode.toUpperCase(Locale.ROOT) : "");
        record.setSession(session);
        record.setExamNameNormalized(examNorm);
        record.setExamDate(examDate);
        record.setExamDay(examDay);
        record.setStartTime(DateTimeParserUtil.normalizeTime(request.getStartTime()));
        record.setEndTime(DateTimeParserUtil.normalizeTime(request.getEndTime()));
        record.setHallNumber(NormalizationUtil.cleanText(request.getHallNumber()));
        record.setBlock(NormalizationUtil.cleanText(request.getBlock()));
        record.setFloor(NormalizationUtil.cleanText(request.getFloor()));
        record.setSeatNumber(NormalizationUtil.cleanText(request.getSeatNumber()));
        record.setRowNumber(NormalizationUtil.cleanText(request.getRowNumber()));
        record.setUpdatedAt(Instant.now());
        record.setUpdatedBy(adminEmail);

        ExamRecord saved = examRecordRepository.save(record);
        log.info("AUDIT | UPDATE_RECORD | {} | recordId={} regNo={}", adminEmail, id, regNorm);
        return toDto(saved);
    }

    public void delete(String id) {
        delete(id, "admin");
    }

    public void delete(String id, String adminEmail) {
        ExamRecord record = examRecordRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Examination seating record not found."));
        String batchId = record.getUploadBatchId();
        examRecordRepository.deleteById(id);
        log.info("AUDIT | DELETE_RECORD | {} | recordId={} regNo={} batchId={}",
                adminEmail, id, record.getRegisterNo(), batchId);
        if (batchId != null && !batchId.isBlank()) {
            uploadHistoryRepository.findById(batchId).ifPresent(h -> {
                h.addAuditLog("DELETE_RECORD", adminEmail,
                        "Permanently deleted record for " + record.getRegisterNo() + " (" + record.getExamName() + ")");
                uploadHistoryRepository.save(h);
            });
        }
    }

    public Map<String, List<String>> getFilterOptions() {
        List<String> examNames = distinctSorted("examName");
        List<String> subjects = distinctSorted("subjectName");
        List<String> halls = distinctSorted("hallNumber");
        List<String> blocks = distinctSorted("block");
        List<String> examDates = mongoTemplate.findDistinct(new Query(), "examDate", ExamRecord.class, LocalDate.class)
                .stream()
                .filter(d -> d != null)
                .sorted()
                .map(DateTimeParserUtil::formatIso)
                .toList();

        Map<String, List<String>> result = new LinkedHashMap<>();
        result.put("examNames", examNames);
        result.put("subjects", subjects);
        result.put("examDates", examDates);
        result.put("halls", halls);
        result.put("blocks", blocks);
        return result;
    }

    private List<String> distinctSorted(String field) {
        return mongoTemplate.findDistinct(new Query(), field, ExamRecord.class, String.class)
                .stream()
                .filter(s -> s != null && !s.isBlank())
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    public ExamRecordDto toDto(ExamRecord record) {
        ExamRecordDto dto = new ExamRecordDto();
        dto.setId(record.getId());
        dto.setRegisterNo(record.getRegisterNo());
        dto.setStudentName(record.getStudentName());
        dto.setExamName(record.getExamName());
        dto.setSubjectName(record.getSubjectName());
        dto.setSubjectCode(record.getSubjectCode());
        dto.setExamDate(DateTimeParserUtil.formatIso(record.getExamDate()));
        dto.setExamDay(record.getExamDay() != null && !record.getExamDay().isBlank()
                ? record.getExamDay()
                : DateTimeParserUtil.deriveDayOfWeek(record.getExamDate()));
        dto.setSession(record.getSession());
        dto.setStartTime(record.getStartTime());
        dto.setEndTime(record.getEndTime());
        dto.setHallNumber(record.getHallNumber());
        dto.setBlock(record.getBlock());
        dto.setFloor(record.getFloor());
        dto.setSeatNumber(record.getSeatNumber());
        dto.setRowNumber(record.getRowNumber());
        dto.setUploadBatchId(record.getUploadBatchId());
        dto.setCreatedAt(record.getCreatedAt());
        dto.setUpdatedAt(record.getUpdatedAt());
        return dto;
    }
}
