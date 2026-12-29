package com.college.exam.service;

import com.college.exam.dto.StudentSearchResponse;
import com.college.exam.exception.ApiException;
import com.college.exam.model.ExamRecord;
import com.college.exam.repository.ExamRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

class StudentSearchServiceTest {

    private ExamRecordRepository repository;
    private StudentSearchService service;

    @BeforeEach
    void setUp() {
        repository = Mockito.mock(ExamRecordRepository.class);
        service = new StudentSearchService(repository);
    }

    @Test
    void rejectsEmptyOrInvalidRegisterNo() {
        ApiException emptyEx = assertThrows(ApiException.class, () -> service.searchByRegisterNo("   "));
        assertEquals(StudentSearchService.MSG_EMPTY_INPUT, emptyEx.getMessage());

        assertThrows(ApiException.class, () -> service.searchByRegisterNo("@@@"));
    }

    @Test
    void returnsNoDataMessageWhenDatabaseIsEmpty() {
        when(repository.count()).thenReturn(0L);
        StudentSearchResponse res = service.searchByRegisterNo("  reg001  ");
        assertFalse(res.isDataAvailable());
        assertEquals(0, res.getCount());
        assertEquals(StudentSearchService.MSG_NO_DATA, res.getMessage());
    }

    @Test
    void returnsNotFoundMessageWhenStudentAbsent() {
        when(repository.count()).thenReturn(5L);
        when(repository.findByRegisterNoNormalizedOrderByExamDateAscStartTimeAsc("REG999")).thenReturn(List.of());

        StudentSearchResponse res = service.searchByRegisterNo("reg999");
        assertTrue(res.isDataAvailable());
        assertEquals(0, res.getCount());
        assertEquals(StudentSearchService.MSG_NOT_FOUND, res.getMessage());
    }

    @Test
    void returnsMultipleExamsAndDerivesMissingDay() {
        ExamRecord e1 = new ExamRecord();
        e1.setRegisterNo("REG101");
        e1.setRegisterNoNormalized("REG101");
        e1.setExamName("Math I");
        e1.setExamDate(LocalDate.of(2026, 5, 14)); // Thursday
        e1.setHallNumber("H1");
        e1.setSeatNumber("S1");

        ExamRecord e2 = new ExamRecord();
        e2.setRegisterNo("REG101");
        e2.setRegisterNoNormalized("REG101");
        e2.setExamName("Physics");
        e2.setExamDate(LocalDate.of(2026, 5, 16)); // Saturday
        e2.setExamDay("Saturday");
        e2.setHallNumber("H2");
        e2.setSeatNumber("S9");

        when(repository.count()).thenReturn(10L);
        when(repository.findByRegisterNoNormalizedOrderByExamDateAscStartTimeAsc("REG101"))
                .thenReturn(List.of(e1, e2));

        StudentSearchResponse res = service.searchByRegisterNo(" reg101 ");
        assertTrue(res.isDataAvailable());
        assertEquals(2, res.getCount());
        assertEquals("Thursday", res.getExams().get(0).getExamDay());
        assertEquals("Saturday", res.getExams().get(1).getExamDay());
    }
}
