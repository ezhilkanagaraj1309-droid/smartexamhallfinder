package com.college.exam.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class DateTimeParserUtilTest {

    @Test
    void parsesCommonDateFormats() {
        assertEquals(LocalDate.of(2026, 5, 14), DateTimeParserUtil.parseDate("2026-05-14"));
        assertEquals(LocalDate.of(2026, 5, 14), DateTimeParserUtil.parseDate("14/05/2026"));
        assertEquals(LocalDate.of(2026, 5, 14), DateTimeParserUtil.parseDate("14-05-2026"));
        assertEquals(LocalDate.of(2026, 5, 14), DateTimeParserUtil.parseDate("14-May-2026"));
        assertEquals(LocalDate.of(2026, 5, 14), DateTimeParserUtil.parseDate("14 May 2026"));
        assertEquals(LocalDate.of(2026, 5, 14), DateTimeParserUtil.parseDate("2026-05-14 00:00:00"));
        assertNull(DateTimeParserUtil.parseDate("not-a-date"));
        assertNull(DateTimeParserUtil.parseDate("   "));
    }

    @Test
    void derivesWeekdayFromDate() {
        assertEquals("Thursday", DateTimeParserUtil.deriveDayOfWeek(LocalDate.of(2026, 5, 14)));
        assertNull(DateTimeParserUtil.deriveDayOfWeek(null));
    }

    @Test
    void normalizesTimesAndSplitsRanges() {
        assertEquals("09:30 AM", DateTimeParserUtil.normalizeTime("9:30am"));
        assertEquals("02:00 PM", DateTimeParserUtil.normalizeTime("14:00"));
        assertEquals("10:15 AM", DateTimeParserUtil.normalizeTime("10.15 a.m."));

        String[] split = DateTimeParserUtil.splitTimeRange("09:30 AM - 12:30 PM");
        assertEquals("09:30 AM", split[0]);
        assertEquals("12:30 PM", split[1]);

        String[] splitTo = DateTimeParserUtil.splitTimeRange("14:00 to 17:00");
        assertEquals("02:00 PM", splitTo[0]);
        assertEquals("05:00 PM", splitTo[1]);

        assertEquals("FN – FORENOON", DateTimeParserUtil.resolveSession("FN", null));
        assertEquals("AN – AFTERNOON", DateTimeParserUtil.resolveSession("Afternoon", null));
        assertEquals("FN – FORENOON", DateTimeParserUtil.resolveSession(null, "09:30 AM"));
        assertEquals("AN – AFTERNOON", DateTimeParserUtil.resolveSession(null, "02:00 PM"));
        assertNull(DateTimeParserUtil.resolveSession(null, null));
    }
}
