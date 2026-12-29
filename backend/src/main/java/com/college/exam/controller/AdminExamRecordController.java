package com.college.exam.controller;

import com.college.exam.dto.ExamRecordDto;
import com.college.exam.dto.ExamRecordUpdateRequest;
import com.college.exam.dto.PagedResponse;
import com.college.exam.service.ExamRecordService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/exams")
public class AdminExamRecordController {

    private final ExamRecordService examRecordService;

    public AdminExamRecordController(ExamRecordService examRecordService) {
        this.examRecordService = examRecordService;
    }

    @GetMapping
    public ResponseEntity<PagedResponse<ExamRecordDto>> listRecords(
            @RequestParam(required = false) String registerNo,
            @RequestParam(required = false) String studentName,
            @RequestParam(required = false) String examName,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) String examDate,
            @RequestParam(required = false) String hallNumber,
            @RequestParam(required = false) String block,
            @RequestParam(required = false) String uploadBatchId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(examRecordService.searchRecords(
                registerNo, studentName, examName, subject, examDate, hallNumber, block, uploadBatchId, page, size
        ));
    }

    @GetMapping("/filters")
    public ResponseEntity<Map<String, List<String>>> getFilterOptions() {
        return ResponseEntity.ok(examRecordService.getFilterOptions());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ExamRecordDto> getById(@PathVariable String id) {
        return ResponseEntity.ok(examRecordService.getById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ExamRecordDto> update(@PathVariable String id,
                                                @Valid @RequestBody ExamRecordUpdateRequest request,
                                                Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.ok(examRecordService.update(id, request, actor));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> delete(@PathVariable String id,
                                                      Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "admin";
        examRecordService.delete(id, actor);
        return ResponseEntity.ok(Map.of("message", "Examination seating record permanently deleted."));
    }
}
