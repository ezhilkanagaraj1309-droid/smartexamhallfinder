package com.college.exam.service;

import com.college.exam.dto.StudentExamResponse;
import com.college.exam.dto.StudentSearchResponse;
import com.college.exam.exception.ApiException;
import com.college.exam.model.ExamRecord;
import com.college.exam.repository.ExamRecordRepository;
import com.college.exam.util.DateTimeParserUtil;
import com.college.exam.util.NormalizationUtil;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

@Service
public class StudentSearchService {

    public static final String MSG_EMPTY_INPUT = "Please enter your Register Number.";
    public static final String MSG_NO_DATA = "Examination seating information has not yet been uploaded by the administrator. Please check again later.";
    public static final String MSG_NOT_FOUND = "No examination seating record found for this register number. Please check your register number or contact your examination office.";

    private final ExamRecordRepository examRecordRepository;

    public StudentSearchService(ExamRecordRepository examRecordRepository) {
        this.examRecordRepository = examRecordRepository;
    }

    public StudentSearchResponse searchByRegisterNo(String rawRegisterNo) {
        String normalized = NormalizationUtil.normalizeRegisterNo(rawRegisterNo);
        if (normalized == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_REGISTER_NO", MSG_EMPTY_INPUT);
        }
        if (!NormalizationUtil.isValidRegisterNo(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REGISTER_NO",
                    "Please enter a valid registration number using letters, numbers, hyphens, or slashes.");
        }

        if (examRecordRepository.count() == 0) {
            return new StudentSearchResponse(normalized, false, 0, MSG_NO_DATA, Collections.emptyList());
        }

        List<ExamRecord> records = examRecordRepository
                .findByRegisterNoNormalizedOrderByExamDateAscStartTimeAsc(normalized);

        if (records.isEmpty()) {
            return new StudentSearchResponse(normalized, true, 0, MSG_NOT_FOUND, Collections.emptyList());
        }

        List<StudentExamResponse> mapped = records.stream().map(this::toResponse).toList();
        return new StudentSearchResponse(normalized, true, mapped.size(), null, mapped);
    }

    private StudentExamResponse toResponse(ExamRecord record) {
        StudentExamResponse dto = new StudentExamResponse();
        dto.setRegisterNo(record.getRegisterNo());
        dto.setStudentName(record.getStudentName());
        dto.setExamName(record.getExamName());
        dto.setSubjectName(record.getSubjectName());
        dto.setSubjectCode(record.getSubjectCode());
        dto.setExamDate(DateTimeParserUtil.formatIso(record.getExamDate()));
        String day = record.getExamDay();
        if ((day == null || day.isBlank()) && record.getExamDate() != null) {
            day = DateTimeParserUtil.deriveDayOfWeek(record.getExamDate());
        }
        dto.setExamDay(day);
        // Do NOT guess missing session information — return only actual uploaded FN/AN session
        dto.setSession(record.getSession());
        dto.setStartTime(record.getStartTime());
        dto.setEndTime(record.getEndTime());
        dto.setHallNumber(record.getHallNumber());
        dto.setBlock(record.getBlock());
        dto.setFloor(record.getFloor());
        dto.setSeatNumber(record.getSeatNumber());
        dto.setRowNumber(record.getRowNumber());
        return dto;
    }
}
