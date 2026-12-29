package com.college.exam.util;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DateTimeParserUtil {

    private static final Pattern ORDINAL_SUFFIX = Pattern.compile("(?i)\\b(\\d{1,2})(st|nd|rd|th)\\b");
    private static final Pattern EXCEL_SERIAL_DATE = Pattern.compile("^(\\d{5})(\\.\\d+)?$");
    private static final Pattern NUMERIC_SLASH_OR_DASH = Pattern.compile("^(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4})$");

    private static final List<DateTimeFormatter> DATE_FORMATTERS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("yyyyMMdd"),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("yyyy/M/d").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("yyyy.M.d").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d/M/yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d-M-yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d.M.yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d-MMM-yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d/MMM/yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d.MMM.yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d-MMM-yy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d/MMM/yy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM yy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d-MMMM-yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMMM yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM d, yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMMM d, yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM d yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMMM d yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("EEE, d MMM yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("EEEE, d MMM yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("EEE, d MMMM yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("EEEE, d MMMM yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d/M/yy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d-M-yy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d.M.yy").toFormatter(Locale.ENGLISH),
            // Fallback for US MM/DD/YYYY exported CSVs (only reached when DD/MM/YYYY fails, e.g. 05/28/2026)
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("M/d/yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("M-d-yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("M.d.yyyy").toFormatter(Locale.ENGLISH)
    );

    private static final List<DateTimeFormatter> TIME_FORMATTERS = List.of(
            DateTimeFormatter.ofPattern("H:mm"),
            DateTimeFormatter.ofPattern("HH:mm:ss"),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("h:mm a").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("h:mma").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("h:mm:ss a").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("h.mm a").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("h.mma").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("h a").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("ha").toFormatter(Locale.ENGLISH),
            DateTimeFormatter.ofPattern("H.mm"),
            DateTimeFormatter.ofPattern("HHmm")
    );

    private static final DateTimeFormatter DISPLAY_TIME_FORMAT = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);

    private DateTimeParserUtil() {
    }

    /**
     * Parse flexible date strings (ISO, DD/MM/YYYY, MM/DD/YYYY fallback, DD-MMM-YYYY, ordinals,
     * Excel serial numbers stored as text) into LocalDate. Returns null when blank or unparseable.
     */
    public static LocalDate parseDate(String raw) {
        String cleaned = NormalizationUtil.cleanText(raw);
        if (cleaned == null) {
            return null;
        }

        // Remove ordinal suffixes like "14th May 2026" -> "14 May 2026"
        String datePart = ORDINAL_SUFFIX.matcher(cleaned).replaceAll("$1");

        // Handle date strings with time suffix e.g. "2026-12-28 00:00:00" or "2026-12-28T00:00:00"
        if (datePart.contains("T")) {
            datePart = datePart.substring(0, datePart.indexOf('T'));
        } else if (datePart.matches("^\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}\\s+.*$")) {
            datePart = datePart.split("\\s+")[0];
        } else if (datePart.matches("^\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{2,4}\\s+.*$")) {
            datePart = datePart.split("\\s+")[0];
        }

        // Handle Excel serial date numbers stored as numeric strings in CSV (e.g., 46384)
        Matcher serialMatcher = EXCEL_SERIAL_DATE.matcher(datePart);
        if (serialMatcher.matches()) {
            long days = Long.parseLong(serialMatcher.group(1));
            if (days >= 36526 && days <= 73050) { // roughly year 2000 - 2100
                return LocalDate.of(1899, 12, 30).plusDays(days);
            }
        }

        // Smart check for explicit MM/DD/YYYY when second component > 12
        Matcher numMatcher = NUMERIC_SLASH_OR_DASH.matcher(datePart);
        if (numMatcher.matches()) {
            int first = Integer.parseInt(numMatcher.group(1));
            int second = Integer.parseInt(numMatcher.group(2));
            int year = Integer.parseInt(numMatcher.group(3));
            if (year >= 2000 && year <= 2100) {
                if (second > 12 && first >= 1 && first <= 12) {
                    try {
                        return LocalDate.of(year, first, second);
                    } catch (RuntimeException ignored) {
                        return null;
                    }
                }
            }
        }

        for (DateTimeFormatter formatter : DATE_FORMATTERS) {
            try {
                LocalDate parsed = LocalDate.parse(datePart, formatter);
                if (parsed.getYear() >= 2000 && parsed.getYear() <= 2100) {
                    return parsed;
                }
            } catch (DateTimeParseException ignored) {
                // try next formatter
            }
        }
        return null;
    }

    /**
     * Derive the full English weekday name (e.g. "Monday") from a LocalDate.
     */
    public static String deriveDayOfWeek(LocalDate date) {
        if (date == null) {
            return null;
        }
        return date.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }

    /**
     * Normalize a time string (e.g. "9:30am", "14:00", "10.00 AM", "0930") into "hh:mm a" format.
     * If unparseable as a strict time, returns cleaned original string so admins can verify/edit.
     */
    public static String normalizeTime(String raw) {
        String cleaned = NormalizationUtil.cleanText(raw);
        if (cleaned == null) {
            return null;
        }
        String candidate = cleaned
                .replaceAll("(?i)\\s+(?:IST|HRS|HR|HOURS)$", "")
                .replace("A.M.", "AM").replace("P.M.", "PM")
                .replace("a.m.", "AM").replace("p.m.", "PM")
                .replace("A.M", "AM").replace("P.M", "PM")
                .replace("a.m", "AM").replace("p.m", "PM")
                .trim();

        for (DateTimeFormatter formatter : TIME_FORMATTERS) {
            try {
                LocalTime time = LocalTime.parse(candidate, formatter);
                return time.format(DISPLAY_TIME_FORMAT).toUpperCase(Locale.ENGLISH);
            } catch (DateTimeParseException ignored) {
                // try next formatter
            }
        }
        return cleaned;
    }

    /**
     * Split a combined timing range like "09:30 AM - 12:30 PM" or "10:00 to 13:00".
     * Returns [startTime, endTime] (endTime may be null if not a range).
     */
    public static String[] splitTimeRange(String raw) {
        String cleaned = NormalizationUtil.cleanText(raw);
        if (cleaned == null) {
            return new String[]{null, null};
        }
        String[] parts = cleaned.split("\\s*(?:-|–|—|\\bto\\b|\\bTO\\b)\\s*", 2);
        if (parts.length == 2) {
            return new String[]{normalizeTime(parts[0]), normalizeTime(parts[1])};
        }
        return new String[]{normalizeTime(parts[0]), null};
    }

    public static String formatIso(LocalDate date) {
        return date == null ? null : date.format(DateTimeFormatter.ISO_LOCAL_DATE);
    }

    /**
     * Normalizes an examination session value to "FN – FORENOON" or "AN – AFTERNOON".
     * Only derives from startTime when session is omitted and startTime is explicitly parseable.
     * Never guesses if neither is supplied.
     */
    public static String resolveSession(String rawSession, String startTime) {
        String s = NormalizationUtil.cleanText(rawSession);
        if (s != null) {
            String upper = s.toUpperCase(Locale.ROOT);
            if (upper.equals("FN") || upper.contains("FORENOON") || upper.contains("MORNING") || upper.startsWith("FN ")) {
                return "FN – FORENOON";
            }
            if (upper.equals("AN") || upper.contains("AFTERNOON") || upper.contains("EVENING") || upper.startsWith("AN ")) {
                return "AN – AFTERNOON";
            }
            return s;
        }

        String t = NormalizationUtil.cleanText(startTime);
        if (t != null) {
            String normalized = normalizeTime(t);
            if (normalized != null) {
                try {
                    LocalTime parsed = LocalTime.parse(normalized, DISPLAY_TIME_FORMAT);
                    return parsed.getHour() < 12 ? "FN – FORENOON" : "AN – AFTERNOON";
                } catch (DateTimeParseException ignored) {
                    // Do not guess session if start time is not strictly parseable
                }
            }
        }
        return null;
    }
}
