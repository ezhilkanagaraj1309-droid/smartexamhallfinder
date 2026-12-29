package com.college.exam.util;

import java.util.Locale;
import java.util.regex.Pattern;

public final class NormalizationUtil {

    private static final Pattern MULTIPLE_SPACES = Pattern.compile("\\s+");
    private static final Pattern INVISIBLE_CHARS = Pattern.compile("[\\uFEFF\\u200B\\u200C\\u200D\\u2060\\p{Cntrl}&&[^\r\n\t]]");
    private static final Pattern VALID_REGISTER_NO = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9\\-/_\\.#]{0,39}$");
    private static final Pattern NUMERIC_DOT_ZERO = Pattern.compile("^(\\d+)\\.0+$");

    private NormalizationUtil() {
    }

    /**
     * Clean general user-supplied text: strip BOM/invisible chars/NBSP, trim, collapse whitespace.
     */
    public static String cleanText(String value) {
        if (value == null) {
            return null;
        }
        String normalizedSpaces = value
                .replace('\u00A0', ' ')
                .replace('\u2007', ' ')
                .replace('\u202F', ' ');
        String withoutInvisible = INVISIBLE_CHARS.matcher(normalizedSpaces).replaceAll("");
        String collapsed = MULTIPLE_SPACES.matcher(withoutInvisible.trim()).replaceAll(" ");
        return collapsed.isEmpty() ? null : collapsed;
    }

    /**
     * Clean and uppercase a registration number strictly as a String to preserve leading zeros.
     * Also strips accidental Excel numeric export artifacts like ".0".
     */
    public static String normalizeRegisterNo(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw
                .replace('\u00A0', ' ')
                .replaceAll("[\\uFEFF\\u200B\\u200C\\u200D\\u2060\\p{Cntrl}]", "")
                .trim();
        // Remove internal whitespace around register numbers if accidentally typed/OCR'd
        cleaned = MULTIPLE_SPACES.matcher(cleaned).replaceAll("");
        // Strip trailing Excel float ".0" while preserving leading zeros
        var dotZero = NUMERIC_DOT_ZERO.matcher(cleaned);
        if (dotZero.matches()) {
            cleaned = dotZero.group(1);
        }
        if (cleaned.isEmpty()) {
            return null;
        }
        return cleaned.toUpperCase(Locale.ROOT);
    }

    public static boolean isValidRegisterNo(String registerNo) {
        if (registerNo == null) {
            return false;
        }
        return VALID_REGISTER_NO.matcher(registerNo.trim()).matches();
    }

    /**
     * Normalize an exam name for composite uniqueness matching.
     */
    public static String normalizeExamName(String raw) {
        String cleaned = cleanText(raw);
        return cleaned == null ? null : cleaned.toUpperCase(Locale.ROOT);
    }

    /**
     * Build a deterministic composite key for duplicate detection across
     * (registerNo, examName, examDate).
     */
    public static String buildCompositeKey(String registerNo, String examName, String isoDate) {
        String reg = normalizeRegisterNo(registerNo);
        String exam = normalizeExamName(examName);
        String date = cleanText(isoDate);
        return (reg == null ? "" : reg) + "|" + (exam == null ? "" : exam) + "|" + (date == null ? "" : date);
    }

    /**
     * Escape literal regex metacharacters for safe MongoDB regex queries.
     */
    public static String escapeRegex(String input) {
        if (input == null) {
            return "";
        }
        return Pattern.quote(input.trim());
    }
}
