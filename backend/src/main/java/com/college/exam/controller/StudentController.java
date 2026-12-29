package com.college.exam.controller;

import com.college.exam.dto.StudentSearchResponse;
import com.college.exam.service.StudentSearchService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/student")
public class StudentController {

    private final StudentSearchService studentSearchService;

    public StudentController(StudentSearchService studentSearchService) {
        this.studentSearchService = studentSearchService;
    }

    @GetMapping({"/seat", "/seat/"})
    public ResponseEntity<StudentSearchResponse> emptySeatSearch() {
        return ResponseEntity.ok(studentSearchService.searchByRegisterNo(""));
    }

    @GetMapping("/seat/{registerNo}")
    public ResponseEntity<StudentSearchResponse> getSeatDetails(@PathVariable String registerNo) {
        return ResponseEntity.ok(studentSearchService.searchByRegisterNo(registerNo));
    }

    @GetMapping({"/exams", "/exams/"})
    public ResponseEntity<StudentSearchResponse> emptyExamsSearch() {
        return ResponseEntity.ok(studentSearchService.searchByRegisterNo(""));
    }

    @GetMapping("/exams/{registerNo}")
    public ResponseEntity<StudentSearchResponse> getStudentExams(@PathVariable String registerNo) {
        return ResponseEntity.ok(studentSearchService.searchByRegisterNo(registerNo));
    }
}
