package com.college.exam.service.parser;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ColumnMappingServiceTest {

    private final ColumnMappingService service = new ColumnMappingService();

    @Test
    void detectsHeaderAliasesWithoutTimeCollision() {
        List<String> headers = List.of(
                "Reg No", "Subject Name", "Date of Exam", "Start Time",
                "End Time", "Exam Hall", "Building", "Floor No", "Seat No", "Row"
        );
        Map<String, Integer> map = service.detectMapping(headers);

        assertEquals(0, map.get(ColumnMappingService.REGISTER_NO));
        assertEquals(1, map.get(ColumnMappingService.SUBJECT_NAME));
        assertEquals(2, map.get(ColumnMappingService.EXAM_DATE));
        assertEquals(3, map.get(ColumnMappingService.START_TIME));
        assertEquals(4, map.get(ColumnMappingService.END_TIME));
        assertNull(map.get(ColumnMappingService.TIME_RANGE));
        assertEquals(5, map.get(ColumnMappingService.HALL_NUMBER));
        assertEquals(6, map.get(ColumnMappingService.BLOCK));
        assertEquals(7, map.get(ColumnMappingService.FLOOR));
        assertEquals(8, map.get(ColumnMappingService.SEAT_NUMBER));
        assertEquals(9, map.get(ColumnMappingService.ROW_NUMBER));
    }

    @Test
    void scoresHeaderRowHigherThanBannerRow() {
        int bannerScore = service.scoreHeaderRow(List.of("Semester Examination Seating Plan", "", ""));
        int headerScore = service.scoreHeaderRow(List.of("Register Number", "Hall No", "Seat No"));
        assertTrue(headerScore > bannerScore);
    }
}
