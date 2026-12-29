package com.college.exam.service.parser;

import com.college.exam.exception.FileProcessingException;
import com.college.exam.util.DateTimeParserUtil;
import com.college.exam.util.NormalizationUtil;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddress;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class ExcelDocumentParser {

    private static final DateTimeFormatter TIME_ONLY_FORMAT = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);
    private final ColumnMappingService columnMappingService;

    public ExcelDocumentParser(ColumnMappingService columnMappingService) {
        this.columnMappingService = columnMappingService;
    }

    public ParsedTableData parse(byte[] bytes, String requestedSheet, int maxRows) {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            int sheetCount = workbook.getNumberOfSheets();
            if (sheetCount == 0) {
                throw new FileProcessingException("The uploaded Excel workbook contains no sheets.");
            }

            List<String> sheetNames = new ArrayList<>();
            for (int i = 0; i < sheetCount; i++) {
                sheetNames.add(workbook.getSheetName(i));
            }

            Sheet sheet;
            if (requestedSheet != null && !requestedSheet.isBlank()) {
                sheet = workbook.getSheet(requestedSheet);
                if (sheet == null) {
                    throw new FileProcessingException("Selected sheet '" + requestedSheet + "' was not found in the workbook.");
                }
            } else {
                // Prefer the first non-empty sheet automatically
                sheet = workbook.getSheetAt(0);
                for (int i = 0; i < sheetCount; i++) {
                    Sheet candidate = workbook.getSheetAt(i);
                    if (candidate.getPhysicalNumberOfRows() > 0) {
                        sheet = candidate;
                        break;
                    }
                }
            }

            DataFormatter formatter = new DataFormatter(Locale.ENGLISH);
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();

            // Pre-index merged regions for fast O(1) lookups on large workbooks
            Map<Long, int[]> mergedCellOrigins = new HashMap<>();
            for (CellRangeAddress region : sheet.getMergedRegions()) {
                int[] origin = {region.getFirstRow(), region.getFirstColumn()};
                for (int mr = region.getFirstRow(); mr <= region.getLastRow(); mr++) {
                    for (int mc = region.getFirstColumn(); mc <= region.getLastColumn(); mc++) {
                        mergedCellOrigins.put(cellKey(mr, mc), origin);
                    }
                }
            }

            List<List<String>> allRows = new ArrayList<>();
            int maxCols = 0;
            int lastRow = sheet.getLastRowNum();

            for (int r = sheet.getFirstRowNum(); r <= lastRow; r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                int lastCell = Math.max(row.getLastCellNum(), 0);
                List<String> values = new ArrayList<>(lastCell);
                boolean hasAnyValue = false;

                for (int c = 0; c < lastCell; c++) {
                    String val = readCellValue(sheet, r, c, mergedCellOrigins, formatter, evaluator);
                    if (val != null && !val.isBlank()) {
                        hasAnyValue = true;
                    }
                    values.add(val == null ? "" : val.trim());
                }

                if (hasAnyValue) {
                    maxCols = Math.max(maxCols, values.size());
                    allRows.add(values);
                }
            }

            if (allRows.isEmpty()) {
                throw new FileProcessingException("The selected Excel sheet '" + sheet.getSheetName() + "' contains no data rows.");
            }

            for (List<String> r : allRows) {
                while (r.size() < maxCols) {
                    r.add("");
                }
            }

            int headerRowIdx = findHeaderRowIndex(allRows);
            List<String> headers = new ArrayList<>();
            List<String> rawHeaderRow = allRows.get(headerRowIdx);
            for (int i = 0; i < rawHeaderRow.size(); i++) {
                String h = rawHeaderRow.get(i);
                headers.add(h.isBlank() ? "Column " + (i + 1) : h);
            }

            List<List<String>> dataRows = new ArrayList<>();
            List<String> warnings = new ArrayList<>();
            int repeatedHeadersSkipped = 0;

            var metadata = StructuredTextHelper.extractContextualMetadata(allRows.subList(0, headerRowIdx));

            for (int i = headerRowIdx + 1; i < allRows.size(); i++) {
                List<String> row = allRows.get(i);
                boolean anyNonEmpty = row.stream().anyMatch(v -> v != null && !v.isBlank());
                if (!anyNonEmpty) {
                    continue;
                }
                if (columnMappingService.looksLikeRepeatedHeader(row, headers)) {
                    repeatedHeadersSkipped++;
                    continue;
                }
                if (dataRows.size() >= maxRows) {
                    warnings.add("File exceeded maximum preview limit of " + maxRows + " rows. Remaining rows were truncated.");
                    break;
                }
                dataRows.add(row);
            }

            if (headerRowIdx > 0) {
                warnings.add("Detected header row at non-empty row #" + (headerRowIdx + 1) + " (skipped banner/title rows above it).");
            }
            if (repeatedHeadersSkipped > 0) {
                warnings.add("Skipped " + repeatedHeadersSkipped + " repeated header row(s).");
            }
            if (sheetCount > 1) {
                warnings.add("Workbook has " + sheetCount + " sheets. Currently previewing '" + sheet.getSheetName() + "'.");
            }

            ParsedTableData result = new ParsedTableData();
            result.setAvailableSheets(sheetNames);
            result.setSelectedSheet(sheet.getSheetName());
            result.setHeaders(headers);
            result.setRows(dataRows);
            result.setContextualMetadata(metadata);
            result.setWarnings(warnings);
            return result;
        } catch (FileProcessingException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new FileProcessingException("Unable to read Excel file. The file may be corrupted, password-protected, or invalid.");
        }
    }

    private long cellKey(int row, int col) {
        return (((long) row) << 32) | (col & 0xFFFFFFFFL);
    }

    private int findHeaderRowIndex(List<List<String>> rows) {
        int bestIdx = 0;
        int bestScore = -1;
        int limit = Math.min(rows.size(), 15);
        for (int i = 0; i < limit; i++) {
            int score = columnMappingService.scoreHeaderRow(rows.get(i));
            if (score > bestScore) {
                bestScore = score;
                bestIdx = i;
            }
        }
        return bestScore >= 10 ? bestIdx : 0;
    }

    private String readCellValue(Sheet sheet,
                                 int rowIdx,
                                 int colIdx,
                                 Map<Long, int[]> mergedCellOrigins,
                                 DataFormatter formatter,
                                 FormulaEvaluator evaluator) {
        int targetRow = rowIdx;
        int targetCol = colIdx;

        int[] origin = mergedCellOrigins.get(cellKey(rowIdx, colIdx));
        if (origin != null) {
            targetRow = origin[0];
            targetCol = origin[1];
        }

        Row row = sheet.getRow(targetRow);
        if (row == null) {
            return "";
        }
        Cell cell = row.getCell(targetCol, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        if (cell == null) {
            return "";
        }

        CellType effectiveType = cell.getCellType();
        if (effectiveType == CellType.FORMULA) {
            try {
                effectiveType = evaluator.evaluateFormulaCell(cell);
            } catch (RuntimeException ex) {
                return NormalizationUtil.cleanText(formatter.formatCellValue(cell));
            }
        }

        if (effectiveType == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(cell)) {
                LocalDateTime dt = cell.getLocalDateTimeCellValue();
                if (dt == null) {
                    return "";
                }
                if (dt.getYear() <= 1900) {
                    return dt.toLocalTime().format(TIME_ONLY_FORMAT).toUpperCase(Locale.ENGLISH);
                }
                return DateTimeParserUtil.formatIso(dt.toLocalDate());
            }
            // Preserve custom zero-padded formats (e.g. "00000000") via DataFormatter first
            String formatted = formatter.formatCellValue(cell, evaluator);
            if (formatted != null && !formatted.contains("E") && !formatted.contains("e")) {
                String cleaned = NormalizationUtil.cleanText(formatted);
                if (cleaned != null) {
                    return cleaned;
                }
            }
            // Avoid scientific notation for long numeric register numbers
            BigDecimal bd = BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros();
            return bd.toPlainString();
        }

        if (effectiveType == CellType.STRING) {
            return NormalizationUtil.cleanText(cell.getStringCellValue());
        }

        String formatted = formatter.formatCellValue(cell, evaluator);
        return NormalizationUtil.cleanText(formatted);
    }
}
