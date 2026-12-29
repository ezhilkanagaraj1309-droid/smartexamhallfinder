package com.college.exam.service.parser;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class ColumnMappingService {

    public static final String REGISTER_NO = "registerNo";
    public static final String STUDENT_NAME = "studentName";
    public static final String EXAM_NAME = "examName";
    public static final String SUBJECT_NAME = "subjectName";
    public static final String SUBJECT_CODE = "subjectCode";
    public static final String EXAM_DATE = "examDate";
    public static final String EXAM_DAY = "examDay";
    public static final String SESSION = "session";
    public static final String START_TIME = "startTime";
    public static final String END_TIME = "endTime";
    public static final String TIME_RANGE = "timeRange";
    public static final String HALL_NUMBER = "hallNumber";
    public static final String BLOCK = "block";
    public static final String FLOOR = "floor";
    public static final String SEAT_NUMBER = "seatNumber";
    public static final String ROW_NUMBER = "rowNumber";

    public static final List<String> ALL_FIELDS = List.of(
            REGISTER_NO, STUDENT_NAME, EXAM_NAME, SUBJECT_NAME, SUBJECT_CODE,
            EXAM_DATE, EXAM_DAY, SESSION, START_TIME, END_TIME, TIME_RANGE,
            HALL_NUMBER, BLOCK, FLOOR, SEAT_NUMBER, ROW_NUMBER
    );

    private static final Pattern CAMEL_LOWER_UPPER = Pattern.compile("([a-z0-9])([A-Z])");
    private static final Pattern CAMEL_UPPER_UPPER = Pattern.compile("([A-Z]+)([A-Z][a-z])");

    private static final Map<String, List<String>> FIELD_ALIASES = new LinkedHashMap<>();

    static {
        FIELD_ALIASES.put(REGISTER_NO, List.of(
                "register number", "registration number", "reg number", "register no",
                "registration no", "reg no", "regno", "reg num", "reg id", "reg code",
                "roll number", "roll no", "rollno", "roll", "student reg no", "student reg",
                "student register number", "student id", "student roll", "candidate id",
                "candidate reg no", "usn", "ht no", "hall ticket no", "hall ticket number",
                "hall ticket", "hallticket", "admit card no", "enrollment no", "enrolment no",
                "reg", "register"
        ));
        FIELD_ALIASES.put(STUDENT_NAME, List.of(
                "student name", "candidate name", "name of the student", "name of student",
                "name of candidate", "full name", "student full name", "learner name",
                "examinee name", "applicant name", "studentname", "name", "student", "candidate"
        ));
        FIELD_ALIASES.put(EXAM_NAME, List.of(
                "exam name", "examination name", "examination", "exam title", "examination title",
                "exam type", "exam"
        ));
        FIELD_ALIASES.put(SUBJECT_NAME, List.of(
                "subject name", "subject title", "course name", "course title",
                "paper name", "paper title", "subject", "course", "paper", "sub name", "sub"
        ));
        FIELD_ALIASES.put(SUBJECT_CODE, List.of(
                "subject code", "course code", "paper code", "sub code", "exam code",
                "subjectcode", "coursecode", "papercode", "code"
        ));
        FIELD_ALIASES.put(EXAM_DATE, List.of(
                "exam date", "examination date", "date of exam", "date of examination",
                "test date", "exam dt", "scheduled date", "allocation date", "date", "dt"
        ));
        FIELD_ALIASES.put(EXAM_DAY, List.of(
                "exam day", "examination day", "weekday", "day of week", "day"
        ));
        FIELD_ALIASES.put(SESSION, List.of(
                "exam session", "examination session", "session name", "fn an", "session", "shift"
        ));
        FIELD_ALIASES.put(START_TIME, List.of(
                "exam start time", "start time", "starting time", "from time", "time from",
                "begin time", "starts at", "start", "from"
        ));
        FIELD_ALIASES.put(END_TIME, List.of(
                "exam end time", "end time", "ending time", "to time", "time to",
                "finish time", "ends at", "end", "until"
        ));
        FIELD_ALIASES.put(TIME_RANGE, List.of(
                "exam timing", "exam time", "examination time", "timing", "timings",
                "time slot", "slot", "schedule", "duration", "session time", "time"
        ));
        FIELD_ALIASES.put(HALL_NUMBER, List.of(
                "hall number", "exam hall", "examination hall", "allocated hall", "hall no",
                "hallno", "room number", "exam room", "room no", "roomno", "room",
                "hall", "venue name", "venue", "classroom", "lab no", "lab"
        ));
        FIELD_ALIASES.put(BLOCK, List.of(
                "building block", "block name", "block no", "block", "building name",
                "building no", "building", "bldg", "blk", "wing", "campus block"
        ));
        FIELD_ALIASES.put(FLOOR, List.of(
                "floor number", "floor no", "floor level", "floor", "level", "storey", "flr"
        ));
        FIELD_ALIASES.put(SEAT_NUMBER, List.of(
                "seat number", "seat no", "seatno", "seat id", "allocated seat",
                "bench seat", "bench no", "bench", "desk no", "desk", "seat"
        ));
        FIELD_ALIASES.put(ROW_NUMBER, List.of(
                "row number", "row no", "rowno", "seating row", "row id", "row"
        ));
    }

    /**
     * Automatically detects mapping from canonical field name -> header column index.
     * Supports camelCase, snake_case, kebab-case, dotted headers, and exact-before-substring matching.
     */
    public Map<String, Integer> detectMapping(List<String> headers) {
        Map<String, Integer> mapping = new LinkedHashMap<>();
        if (headers == null || headers.isEmpty()) {
            return mapping;
        }

        boolean[] usedColumns = new boolean[headers.size()];
        String[] normalizedHeaders = headers.stream()
                .map(this::normalizeHeader)
                .toArray(String[]::new);

        // Pass 1: Exact alias matches
        for (Map.Entry<String, List<String>> entry : FIELD_ALIASES.entrySet()) {
            String field = entry.getKey();
            for (String alias : entry.getValue()) {
                for (int i = 0; i < normalizedHeaders.length; i++) {
                    if (usedColumns[i] || normalizedHeaders[i].isEmpty()) {
                        continue;
                    }
                    if (normalizedHeaders[i].equals(alias)) {
                        mapping.put(field, i);
                        usedColumns[i] = true;
                        break;
                    }
                }
                if (mapping.containsKey(field)) {
                    break;
                }
            }
        }

        // Pass 2: Compact (whitespace-removed) exact matches (handles e.g. "regnum", "hallnumber", "seatnumber")
        for (Map.Entry<String, List<String>> entry : FIELD_ALIASES.entrySet()) {
            String field = entry.getKey();
            if (mapping.containsKey(field)) {
                continue;
            }
            for (String alias : entry.getValue()) {
                String compactAlias = alias.replace(" ", "");
                if (compactAlias.length() < 3) {
                    continue;
                }
                for (int i = 0; i < normalizedHeaders.length; i++) {
                    if (usedColumns[i] || normalizedHeaders[i].isEmpty()) {
                        continue;
                    }
                    String compactHeader = normalizedHeaders[i].replace(" ", "");
                    if (compactHeader.equals(compactAlias)) {
                        mapping.put(field, i);
                        usedColumns[i] = true;
                        break;
                    }
                }
                if (mapping.containsKey(field)) {
                    break;
                }
            }
        }

        // Pass 3: Word-bounded contains matches (e.g. "Student Register Number (2026)")
        for (Map.Entry<String, List<String>> entry : FIELD_ALIASES.entrySet()) {
            String field = entry.getKey();
            if (mapping.containsKey(field)) {
                continue;
            }
            for (String alias : entry.getValue()) {
                if (alias.length() < 3) {
                    continue;
                }
                // Avoid matching "student name" to "exam name" or "exam" to "examinee"
                Pattern boundaryPattern = Pattern.compile("\\b" + Pattern.quote(alias) + "\\b");
                for (int i = 0; i < normalizedHeaders.length; i++) {
                    if (usedColumns[i] || normalizedHeaders[i].isEmpty()) {
                        continue;
                    }
                    if (field.equals(EXAM_NAME) && normalizedHeaders[i].contains("student")) {
                        continue;
                    }
                    if (field.equals(REGISTER_NO) && normalizedHeaders[i].contains("hall") && !normalizedHeaders[i].contains("ticket")) {
                        continue;
                    }
                    if (boundaryPattern.matcher(normalizedHeaders[i]).find()) {
                        mapping.put(field, i);
                        usedColumns[i] = true;
                        break;
                    }
                }
                if (mapping.containsKey(field)) {
                    break;
                }
            }
        }

        return mapping;
    }

    /**
     * Returns true when automatic column recognition missed any core field so the UI
     * should prompt the administrator to review manual column mapping.
     */
    public boolean isUncertainMapping(Map<String, Integer> mapping) {
        if (mapping == null) {
            return true;
        }
        return !mapping.containsKey(REGISTER_NO)
                || !mapping.containsKey(HALL_NUMBER)
                || !mapping.containsKey(SEAT_NUMBER)
                || (!mapping.containsKey(EXAM_NAME) && !mapping.containsKey(SUBJECT_NAME) && !mapping.containsKey(SUBJECT_CODE))
                || !mapping.containsKey(EXAM_DATE);
    }

    /**
     * Scores how likely a row is to be a header row (used to skip title banners in Excel/CSV/PDF).
     */
    public int scoreHeaderRow(List<String> row) {
        if (row == null || row.isEmpty()) {
            return 0;
        }
        Map<String, Integer> detected = detectMapping(row);
        int score = detected.size() * 10;
        if (detected.containsKey(REGISTER_NO)) {
            score += 15;
        }
        if (detected.containsKey(STUDENT_NAME)) {
            score += 8;
        }
        if (detected.containsKey(HALL_NUMBER)) {
            score += 10;
        }
        if (detected.containsKey(SEAT_NUMBER)) {
            score += 10;
        }
        return score;
    }

    public boolean looksLikeRepeatedHeader(List<String> row, List<String> headers) {
        if (row == null || headers == null || row.isEmpty()) {
            return false;
        }
        int matches = 0;
        int checked = 0;
        for (int i = 0; i < Math.min(row.size(), headers.size()); i++) {
            String cellNorm = normalizeHeader(row.get(i));
            String headNorm = normalizeHeader(headers.get(i));
            if (!headNorm.isEmpty()) {
                checked++;
                if (cellNorm.equals(headNorm)) {
                    matches++;
                }
            }
        }
        return checked >= 3 && matches >= Math.max(2, (int) Math.ceil(checked * 0.6));
    }

    public String normalizeHeader(String raw) {
        if (raw == null) {
            return "";
        }
        String cleaned = raw
                .replace('\u00A0', ' ')
                .replaceAll("[\\p{Cntrl}\\uFEFF\\u200B\\u200C\\u200D\\u2060]", "")
                .replaceAll("[_\\-./()\\[\\]:#]+", " ")
                .trim();
        // Split camelCase / PascalCase headers: "RegisterNumber" -> "Register Number"
        cleaned = CAMEL_UPPER_UPPER.matcher(cleaned).replaceAll("$1 $2");
        cleaned = CAMEL_LOWER_UPPER.matcher(cleaned).replaceAll("$1 $2");
        return cleaned
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(Locale.ROOT);
    }
}
