package com.college.exam.service.parser;

import com.college.exam.util.DateTimeParserUtil;
import com.college.exam.util.NormalizationUtil;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shared helper for extracting structured seating tables and per-page header metadata
 * from free-form PDF or OCR text lines. Never invents data; preserves uncertain lines for review.
 */
public final class StructuredTextHelper {

    private static final Pattern KV_META_EXAM = Pattern.compile("(?i)(?:exam(?:ination)?\\s*(?:name|title)?|subject)\\s*[:\\-]\\s*(.+)$");
    private static final Pattern KV_META_DATE = Pattern.compile("(?i)(?:exam\\s*)?date\\s*[:\\-]\\s*([A-Za-z0-9\\-/. ,]+)");
    private static final Pattern KV_META_TIME = Pattern.compile("(?i)(?:exam\\s*)?(?:time|timing|timings|session)\\s*[:\\-]\\s*([0-9:.apmAPM\\s\\-–—toTO]+)");
    private static final Pattern KV_META_HALL = Pattern.compile("(?i)(?:hall|room|venue)\\s*(?:no\\.?|number)?\\s*[:\\-]\\s*([A-Za-z0-9\\-_/ ]+)");
    private static final Pattern KV_META_BLOCK = Pattern.compile("(?i)(?:block|building)\\s*(?:name|no\\.?)?\\s*[:\\-]\\s*([A-Za-z0-9\\-_/ ]+)");
    private static final Pattern KV_META_FLOOR = Pattern.compile("(?i)floor\\s*(?:no\\.?|number)?\\s*[:\\-]\\s*([A-Za-z0-9\\-_/ ]+)");

    private static final Pattern REGISTER_TOKEN = Pattern.compile("\\b([A-Z]{0,6}[0-9]{4,}[A-Z0-9\\-/]*)\\b");
    private static final Pattern DATE_TOKEN = Pattern.compile("\\b(\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}|\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{2,4}|\\d{1,2}[-\\s][A-Za-z]{3,9}[-\\s]\\d{4})\\b");
    private static final Pattern TIME_RANGE_TOKEN = Pattern.compile("(?i)(\\d{1,2}[:.]\\d{2}\\s*(?:AM|PM)?\\s*(?:-|–|—|to)\\s*\\d{1,2}[:.]\\d{2}\\s*(?:AM|PM)?)");

    private StructuredTextHelper() {
    }

    public static Map<String, String> extractContextualMetadata(List<List<String>> bannerRows) {
        List<String> lines = new ArrayList<>();
        for (List<String> r : bannerRows) {
            String joined = String.join(" ", r.stream().filter(s -> s != null && !s.isBlank()).toList());
            if (!joined.isBlank()) {
                lines.add(joined);
            }
        }
        return extractContextualMetadataFromLines(lines);
    }

    public static Map<String, String> extractContextualMetadataFromLines(List<String> lines) {
        Map<String, String> meta = new LinkedHashMap<>();
        for (String rawLine : lines) {
            String line = NormalizationUtil.cleanText(rawLine);
            if (line == null) {
                continue;
            }
            matchMeta(KV_META_EXAM, line, ColumnMappingService.EXAM_NAME, meta);
            matchMeta(KV_META_DATE, line, ColumnMappingService.EXAM_DATE, meta);
            matchMeta(KV_META_TIME, line, ColumnMappingService.TIME_RANGE, meta);
            matchMeta(KV_META_HALL, line, ColumnMappingService.HALL_NUMBER, meta);
            matchMeta(KV_META_BLOCK, line, ColumnMappingService.BLOCK, meta);
            matchMeta(KV_META_FLOOR, line, ColumnMappingService.FLOOR, meta);
        }
        return meta;
    }

    private static void matchMeta(Pattern pattern, String line, String key, Map<String, String> meta) {
        Matcher m = pattern.matcher(line);
        if (m.find()) {
            String val = NormalizationUtil.cleanText(m.group(1));
            if (val != null) {
                meta.put(key, val);
            }
        }
    }

    /**
     * Converts raw text lines (from PDFBox or OCR) into a ParsedTableData object.
     * Supports pipe/tab/comma/multi-space delimited tables across ALL pages, skips repeated headers,
     * and falls back to heuristic extraction when headers are absent.
     */
    public static ParsedTableData parseTextLines(List<String> rawLines,
                                                 ColumnMappingService columnMappingService,
                                                 int maxRows,
                                                 String sourceLabel) {
        List<String> lines = rawLines.stream()
                .map(s -> s == null ? "" : s.replace('\u00A0', ' ').trim())
                .filter(s -> !s.isEmpty())
                .toList();

        ParsedTableData result = new ParsedTableData();
        result.setRawExtractedText(String.join("\n", lines));
        List<String> warnings = new ArrayList<>();

        if (lines.isEmpty()) {
            result.setWarnings(List.of("No readable text was extracted from the " + sourceLabel + "."));
            return result;
        }

        // First detect a structured header line using multiple delimiter strategies
        int bestHeaderIdx = -1;
        int bestScore = 0;
        String bestDelimiterRegex = null;

        String[] candidateDelimiters = {"\\s*\\|\\s*", "\\t+", "\\s*,\\s*", "\\s{2,}"};
        int searchLimit = Math.min(lines.size(), 40);

        for (int i = 0; i < searchLimit; i++) {
            String line = lines.get(i);
            for (String regex : candidateDelimiters) {
                List<String> tokens = splitClean(line, regex);
                if (tokens.size() >= 3) {
                    int score = columnMappingService.scoreHeaderRow(tokens);
                    if (score > bestScore) {
                        bestScore = score;
                        bestHeaderIdx = i;
                        bestDelimiterRegex = regex;
                    }
                }
            }
        }

        if (bestHeaderIdx >= 0 && bestScore >= 20 && bestDelimiterRegex != null) {
            result.setContextualMetadata(extractContextualMetadataFromLines(lines.subList(0, bestHeaderIdx)));
            List<String> headers = splitClean(lines.get(bestHeaderIdx), bestDelimiterRegex);
            result.setHeaders(headers);

            List<List<String>> rows = new ArrayList<>();
            int unparsedCount = 0;
            int repeatedHeadersSkipped = 0;
            for (int i = bestHeaderIdx + 1; i < lines.size(); i++) {
                if (rows.size() >= maxRows) {
                    warnings.add("Reached maximum preview row limit (" + maxRows + ").");
                    break;
                }
                String line = lines.get(i);
                if (isLikelyFooterOrSeparator(line) || looksLikeMetadataLine(line)) {
                    continue;
                }
                List<String> cells = splitClean(line, bestDelimiterRegex);
                // Fallback to single-space split if PDFBox collapsed columns
                if (cells.size() < 3 && "\\s{2,}".equals(bestDelimiterRegex)) {
                    List<String> spaceCells = splitClean(line, "\\s+");
                    if (spaceCells.size() == headers.size()) {
                        cells = spaceCells;
                    }
                }
                if (cells.size() < 2) {
                    unparsedCount++;
                    continue;
                }
                // Skip repeated table headers on subsequent PDF pages
                if (columnMappingService.looksLikeRepeatedHeader(cells, headers)) {
                    repeatedHeadersSkipped++;
                    continue;
                }
                while (cells.size() < headers.size()) {
                    cells.add("");
                }
                if (cells.size() > headers.size()) {
                    List<String> normalized = new ArrayList<>(cells.subList(0, headers.size() - 1));
                    normalized.add(String.join(" ", cells.subList(headers.size() - 1, cells.size())));
                    cells = normalized;
                }
                rows.add(cells);
            }
            result.setRows(rows);
            if (repeatedHeadersSkipped > 0) {
                warnings.add("Skipped " + repeatedHeadersSkipped + " repeated header row(s) across pages.");
            }
            if (unparsedCount > 0) {
                warnings.add(unparsedCount + " line(s) from the " + sourceLabel + " could not be reliably matched to table columns and were skipped. Please verify against the raw extracted text.");
            }
            if (rows.isEmpty()) {
                warnings.add("Header row was detected in the " + sourceLabel + ", but no table rows could be parsed automatically. Review the raw text or upload Excel/CSV for best accuracy.");
            }
            result.setWarnings(warnings);
            return result;
        }

        // Fallback: heuristic extraction per line while updating contextual metadata as pages progress
        Map<String, String> rollingMeta = new LinkedHashMap<>();
        List<String> standardHeaders = List.of(
                "Register Number", "Student Name", "Exam Name", "Exam Date", "Timing",
                "Hall Number", "Block", "Floor", "Seat Number", "Row Number"
        );
        result.setHeaders(standardHeaders);

        List<List<String>> rows = new ArrayList<>();
        for (String line : lines) {
            if (rows.size() >= maxRows) {
                warnings.add("Reached maximum preview row limit (" + maxRows + ").");
                break;
            }
            if (isLikelyFooterOrSeparator(line)) {
                continue;
            }
            if (looksLikeMetadataLine(line)) {
                rollingMeta.putAll(extractContextualMetadataFromLines(List.of(line)));
                continue;
            }
            Matcher regMatcher = REGISTER_TOKEN.matcher(line.toUpperCase(Locale.ROOT));
            if (!regMatcher.find()) {
                continue;
            }
            String regNo = regMatcher.group(1);
            String remainder = line.replace(regNo, " ").trim();

            String dateStr = "";
            Matcher dm = DATE_TOKEN.matcher(remainder);
            if (dm.find()) {
                LocalDate parsedDate = DateTimeParserUtil.parseDate(dm.group(1));
                dateStr = parsedDate != null ? DateTimeParserUtil.formatIso(parsedDate) : dm.group(1);
                remainder = remainder.replace(dm.group(1), " ").trim();
            }

            String timeStr = "";
            Matcher tm = TIME_RANGE_TOKEN.matcher(remainder);
            if (tm.find()) {
                timeStr = NormalizationUtil.cleanText(tm.group(1));
                remainder = remainder.replace(tm.group(1), " ").trim();
            }

            String hall = extractLabeledToken(remainder, "(?i)\\b(?:hall|room)\\s*(?:no\\.?|#)?\\s*[:\\-]?\\s*([A-Za-z0-9\\-/]+)");
            String block = extractLabeledToken(remainder, "(?i)\\b(?:block|bldg|building)\\s*[:\\-]?\\s*([A-Za-z0-9\\-/]+)");
            String floor = extractLabeledToken(remainder, "(?i)\\bfloor\\s*[:\\-]?\\s*([A-Za-z0-9\\-/]+)");
            String seat = extractLabeledToken(remainder, "(?i)\\bseat\\s*(?:no\\.?|#)?\\s*[:\\-]?\\s*([A-Za-z0-9\\-/]+)");
            String row = extractLabeledToken(remainder, "(?i)\\brow\\s*(?:no\\.?|#)?\\s*[:\\-]?\\s*([A-Za-z0-9\\-/]+)");
            String studentName = extractLabeledToken(remainder, "(?i)\\bname\\s*[:\\-]\\s*([A-Za-z .']{2,40})");

            rows.add(Arrays.asList(
                    regNo,
                    studentName,
                    rollingMeta.getOrDefault(ColumnMappingService.EXAM_NAME, ""),
                    dateStr.isEmpty() ? rollingMeta.getOrDefault(ColumnMappingService.EXAM_DATE, "") : dateStr,
                    (timeStr == null || timeStr.isEmpty()) ? rollingMeta.getOrDefault(ColumnMappingService.TIME_RANGE, "") : timeStr,
                    hall.isEmpty() ? rollingMeta.getOrDefault(ColumnMappingService.HALL_NUMBER, "") : hall,
                    block.isEmpty() ? rollingMeta.getOrDefault(ColumnMappingService.BLOCK, "") : block,
                    floor.isEmpty() ? rollingMeta.getOrDefault(ColumnMappingService.FLOOR, "") : floor,
                    seat,
                    row
            ));
        }

        result.setContextualMetadata(rollingMeta);
        result.setRows(rows);
        warnings.add("Automatic column headers were not clearly detected in the " + sourceLabel + ". Heuristic extraction was used — please review and edit rows carefully before importing.");
        result.setWarnings(warnings);
        return result;
    }

    private static List<String> splitClean(String line, String regex) {
        return new ArrayList<>(Arrays.stream(line.split(regex))
                .map(s -> s == null ? "" : s.trim())
                .filter(s -> !s.isEmpty())
                .toList());
    }

    public static boolean isLikelyFooterOrSeparator(String line) {
        return line.matches("^[-_=*+|\\s]{3,}$")
                || line.matches("(?i)^page\\s+\\d+(\\s+of\\s+\\d+)?$");
    }

    public static boolean looksLikeMetadataLine(String line) {
        return line.matches("(?i)^(?:exam(?:ination)?|subject|date|time|timing|timings|hall|room|block|building|floor)\\s*[:\\-].*");
    }

    private static String extractLabeledToken(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1).trim() : "";
    }
}
