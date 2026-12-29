package com.college.exam.service;

import com.college.exam.dto.UploadPreviewRowDto;
import com.college.exam.model.ExamRecord;
import com.college.exam.repository.ExamRecordRepository;
import com.college.exam.util.DateTimeParserUtil;
import com.college.exam.util.NormalizationUtil;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Single authoritative validation service shared by:
 * - PDF extraction preview rows
 * - Inline edited & re-validated rows
 * - Final import confirmation
 * - Saved examination record editing
 */
@Service
public class CommonRecordValidationService {

    private static final DateTimeFormatter DISPLAY_TIME_FORMAT = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);

    private final ExamRecordRepository examRecordRepository;

    public CommonRecordValidationService(ExamRecordRepository examRecordRepository) {
        this.examRecordRepository = examRecordRepository;
    }

    public ValidationOutcome validatePreviewRow(UploadPreviewRowDto dto,
                                                Map<String, Integer> firstSeenKeys,
                                                double minOcrConfidence,
                                                boolean isRevalidation) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        String studentName = NormalizationUtil.cleanText(dto.getStudentName());
        String regNorm = NormalizationUtil.normalizeRegisterNo(dto.getRegisterNo());
        String examName = NormalizationUtil.cleanText(dto.getExamName());
        String subjectName = NormalizationUtil.cleanText(dto.getSubjectName());
        String subjectCode = NormalizationUtil.cleanText(dto.getSubjectCode());
        String rawDate = dto.getExamDate();
        LocalDate parsedDate = DateTimeParserUtil.parseDate(rawDate);
        String isoDate = parsedDate != null ? DateTimeParserUtil.formatIso(parsedDate) : NormalizationUtil.cleanText(rawDate);
        String rawDay = NormalizationUtil.cleanText(dto.getExamDay());
        String derivedDay = parsedDate != null ? DateTimeParserUtil.deriveDayOfWeek(parsedDate) : null;
        String finalDay = derivedDay != null ? derivedDay : rawDay;

        if (rawDay != null && derivedDay != null && !rawDay.equalsIgnoreCase(derivedDay)) {
            warnings.add("Day '" + rawDay + "' corrected to '" + derivedDay + "' to match Examination Date.");
        }

        // Strict session validation: FN or AN only — NEVER guess!
        String rawSession = NormalizationUtil.cleanText(dto.getSession());
        String normalizedSession = null;
        if (rawSession != null) {
            String upper = rawSession.toUpperCase(Locale.ROOT);
            if (upper.equals("FN") || upper.startsWith("FN ") || upper.equals("FORENOON") || upper.startsWith("FN–") || upper.startsWith("FN-")) {
                normalizedSession = "FN";
            } else if (upper.equals("AN") || upper.startsWith("AN ") || upper.equals("AFTERNOON") || upper.startsWith("AN–") || upper.startsWith("AN-")) {
                normalizedSession = "AN";
            } else {
                errors.add("Invalid Session '" + rawSession + "' (must be FN or AN).");
                normalizedSession = rawSession;
            }
        }

        String startRaw = NormalizationUtil.cleanText(dto.getStartTime());
        String endRaw = NormalizationUtil.cleanText(dto.getEndTime());
        String startNorm = startRaw != null ? DateTimeParserUtil.normalizeTime(startRaw) : null;
        String endNorm = endRaw != null ? DateTimeParserUtil.normalizeTime(endRaw) : null;
        LocalTime startLocal = parseDisplayTime(startNorm);
        LocalTime endLocal = parseDisplayTime(endNorm);

        if (startRaw != null && startLocal == null) {
            errors.add("Invalid Start Time '" + startRaw + "'.");
        }
        if (endRaw != null && endLocal == null) {
            errors.add("Invalid End Time '" + endRaw + "'.");
        }
        if (startLocal != null && endLocal != null && !endLocal.isAfter(startLocal)) {
            errors.add("End Time must be later than Start Time.");
        }

        String hallNumber = NormalizationUtil.cleanText(dto.getHallNumber());
        String floor = NormalizationUtil.cleanText(dto.getFloor());
        String block = NormalizationUtil.cleanText(dto.getBlock());
        String seatNumber = NormalizationUtil.cleanText(dto.getSeatNumber());
        String rowNumber = NormalizationUtil.cleanText(dto.getSeatingRowNumber());

        // Required field checks
        if (studentName == null) {
            errors.add("Missing Student Name.");
        }
        if (regNorm == null) {
            errors.add("Missing Register Number.");
        } else if (!NormalizationUtil.isValidRegisterNo(regNorm)) {
            errors.add("Invalid Register Number '" + regNorm + "'.");
        }
        if (examName == null) {
            errors.add("Missing Examination Name.");
        }
        if (subjectName == null) {
            errors.add("Missing Subject Name.");
        }
        if (subjectCode == null) {
            errors.add("Missing Subject Code.");
        }
        if (parsedDate == null) {
            errors.add(rawDate == null || rawDate.isBlank()
                    ? "Missing Examination Date."
                    : "Invalid Examination Date '" + rawDate + "'.");
        }
        if (hallNumber == null) {
            errors.add("Missing Examination Hall Number.");
        }
        if (seatNumber == null) {
            errors.add("Missing Seat Number.");
        }

        // Non-blocking review warnings
        if (normalizedSession == null) {
            warnings.add("Session (FN/AN) not provided.");
        }
        if (floor == null) {
            warnings.add("Floor not provided.");
        }
        if (block == null) {
            warnings.add("Block not provided.");
        }
        if (dto.getOcrConfidence() != null && dto.getOcrConfidence() < minOcrConfidence) {
            warnings.add("Low OCR confidence (" + dto.getOcrConfidence() + "%). Manual verification required.");
        }

        // Persist normalized values back on DTO
        dto.setStudentName(studentName);
        dto.setRegisterNo(regNorm != null ? regNorm : NormalizationUtil.cleanText(dto.getRegisterNo()));
        dto.setExamName(examName);
        dto.setSubjectName(subjectName);
        dto.setSubjectCode(subjectCode);
        dto.setExamDate(isoDate);
        dto.setExamDay(finalDay);
        dto.setSession(normalizedSession);
        dto.setStartTime(startNorm);
        dto.setEndTime(endNorm);
        dto.setHallNumber(hallNumber);
        dto.setFloor(floor);
        dto.setBlock(block);
        dto.setSeatNumber(seatNumber);
        dto.setSeatingRowNumber(rowNumber);

        List<String> messages = new ArrayList<>();
        messages.addAll(errors);
        messages.addAll(warnings);

        if (!errors.isEmpty()) {
            dto.setStatus(UploadPreviewRowDto.ValidationStatus.INVALID);
            dto.setIncluded(false);
            dto.setMessages(messages);
            return ValidationOutcome.INVALID;
        }

        // Duplicate detection using business key: (RegisterNo, ExamName, SubjectCode, ExamDate, Session)
        String key = buildBusinessKey(regNorm, examName, subjectCode, isoDate, normalizedSession);
        if (firstSeenKeys != null) {
            if (firstSeenKeys.containsKey(key)) {
                messages.add("Duplicate examination record (matches row #" + firstSeenKeys.get(key) + " in this upload).");
                dto.setStatus(UploadPreviewRowDto.ValidationStatus.DUPLICATE_IN_FILE);
                if (!isRevalidation) {
                    dto.setIncluded(false);
                }
                dto.setMessages(messages);
                return ValidationOutcome.DUPLICATE;
            }
            firstSeenKeys.put(key, dto.getRowNumber());
        }

        Optional<ExamRecord> conflict = findDatabaseConflict(regNorm, examName, subjectCode, parsedDate, normalizedSession, null);
        if (conflict.isPresent()) {
            ExamRecord existing = conflict.get();
            messages.add("Duplicate examination record (conflicts with saved record: " + existing.getRegisterNo()
                    + " / " + existing.getExamName()
                    + " / " + (existing.getSubjectCode() != null ? existing.getSubjectCode() : "")
                    + " on " + DateTimeParserUtil.formatIso(existing.getExamDate())
                    + (existing.getHallNumber() != null ? ", Hall " + existing.getHallNumber() : "") + ").");
            dto.setStatus(UploadPreviewRowDto.ValidationStatus.DUPLICATE_IN_DB);
            dto.setExistingRecordId(existing.getId());
            if (!isRevalidation) {
                dto.setDuplicateAction(UploadPreviewRowDto.DuplicateAction.SKIP);
            }
            dto.setMessages(messages);
            return ValidationOutcome.DUPLICATE;
        }

        if (!warnings.isEmpty()) {
            dto.setStatus(UploadPreviewRowDto.ValidationStatus.WARNING);
            if (!isRevalidation && dto.getOcrConfidence() != null && dto.getOcrConfidence() < minOcrConfidence) {
                dto.setIncluded(false);
            }
            dto.setMessages(messages);
            return ValidationOutcome.WARNING;
        }

        dto.setStatus(UploadPreviewRowDto.ValidationStatus.VALID);
        dto.setMessages(messages);
        return ValidationOutcome.VALID;
    }

    public Optional<ExamRecord> findDatabaseConflict(String regNorm,
                                                     String examName,
                                                     String subjectCode,
                                                     LocalDate examDate,
                                                     String session,
                                                     String excludeRecordId) {
        String examNorm = NormalizationUtil.normalizeExamName(examName);
        String codeNorm = subjectCode != null ? subjectCode.trim().toUpperCase(Locale.ROOT) : "";
        String sessNorm = session != null ? session.trim().toUpperCase(Locale.ROOT) : "";

        // First check by exact business key including subjectCode + session
        List<ExamRecord> candidates = examRecordRepository
                .findByRegisterNoNormalizedAndExamNameNormalizedAndExamDateAndSubjectCodeNormalized(
                        regNorm, examNorm, examDate, codeNorm
                );
        for (ExamRecord c : candidates) {
            if (excludeRecordId != null && excludeRecordId.equals(c.getId())) {
                continue;
            }
            String existingSess = normalizeSessionKey(c.getSession());
            if (sessNorm.isEmpty() || existingSess.isEmpty() || existingSess.equals(sessNorm)) {
                return Optional.of(c);
            }
        }

        // Also check legacy unique index key (registerNo, examName, examDate) to prevent DuplicateKeyException
        Optional<ExamRecord> legacy = examRecordRepository
                .findByRegisterNoNormalizedAndExamNameNormalizedAndExamDate(regNorm, examNorm, examDate);
        if (legacy.isPresent() && (excludeRecordId == null || !excludeRecordId.equals(legacy.get().getId()))) {
            return legacy;
        }
        return Optional.empty();
    }

    public String buildBusinessKey(String regNorm, String examName, String subjectCode, String isoDate, String session) {
        String examNorm = NormalizationUtil.normalizeExamName(examName);
        String codeNorm = subjectCode != null ? subjectCode.trim().toUpperCase(Locale.ROOT) : "";
        String sessNorm = normalizeSessionKey(session);
        return (regNorm == null ? "" : regNorm) + "|" +
                (examNorm == null ? "" : examNorm) + "|" +
                codeNorm + "|" +
                (isoDate == null ? "" : isoDate) + "|" +
                sessNorm;
    }

    private String normalizeSessionKey(String s) {
        if (s == null) return "";
        String u = s.trim().toUpperCase(Locale.ROOT);
        if (u.startsWith("FN") || u.contains("FORENOON")) return "FN";
        if (u.startsWith("AN") || u.contains("AFTERNOON")) return "AN";
        return u;
    }

    private LocalTime parseDisplayTime(String normalized) {
        if (normalized == null || normalized.isBlank()) return null;
        try {
            return LocalTime.parse(normalized, DISPLAY_TIME_FORMAT);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    public enum ValidationOutcome {
        VALID,
        WARNING,
        INVALID,
        DUPLICATE
    }
}
