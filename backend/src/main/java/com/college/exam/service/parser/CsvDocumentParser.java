package com.college.exam.service.parser;

import com.college.exam.exception.FileProcessingException;
import com.college.exam.util.NormalizationUtil;
import com.opencsv.CSVParser;
import com.opencsv.CSVParserBuilder;
import com.opencsv.CSVReader;
import com.opencsv.CSVReaderBuilder;
import com.opencsv.exceptions.CsvException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Component
public class CsvDocumentParser {

    private final ColumnMappingService columnMappingService;

    public CsvDocumentParser(ColumnMappingService columnMappingService) {
        this.columnMappingService = columnMappingService;
    }

    public ParsedTableData parse(byte[] bytes, int maxRows) {
        if (bytes == null || bytes.length == 0) {
            throw new FileProcessingException("The uploaded CSV file is empty.");
        }

        DecodedText decoded = decodeSmart(bytes);
        String content = decoded.text();
        // Normalize all line endings (CRLF, CR -> LF) and strip leading BOM
        if (content.startsWith("\uFEFF")) {
            content = content.substring(1);
        }
        content = content.replace("\r\n", "\n").replace('\r', '\n');

        if (content.isBlank()) {
            throw new FileProcessingException("The uploaded CSV file is empty.");
        }

        char delimiter = detectDelimiter(content);
        List<String> warnings = new ArrayList<>();
        if (!"UTF-8".equals(decoded.charsetName())) {
            warnings.add("Detected " + decoded.charsetName() + " encoding and converted text automatically.");
        }
        if (delimiter != ',') {
            warnings.add("Detected custom delimiter '" + (delimiter == '\t' ? "TAB" : delimiter) + "'.");
        }

        List<String[]> rawLines;
        try {
            rawLines = readWithOpenCsv(content, delimiter, false);
        } catch (IOException | CsvException ex) {
            // Retry with relaxed quote handling for messy real-world college CSV exports
            try {
                rawLines = readWithOpenCsv(content, delimiter, true);
                warnings.add("CSV contained unbalanced quotation marks; parsed in relaxed mode. Please verify extracted columns.");
            } catch (IOException | CsvException retryEx) {
                throw new FileProcessingException("Unable to parse CSV file. Please verify the quoting and delimiter formatting.");
            }
        }

        List<List<String>> allRows = new ArrayList<>();
        int maxCols = 0;
        for (String[] line : rawLines) {
            if (line == null) {
                continue;
            }
            List<String> row = new ArrayList<>(line.length);
            boolean hasValue = false;
            for (String cell : line) {
                // Keep strictly as String so leading zeros in register numbers are preserved
                String cleaned = NormalizationUtil.cleanText(cell);
                if (cleaned != null) {
                    hasValue = true;
                }
                row.add(cleaned == null ? "" : cleaned);
            }
            if (hasValue) {
                maxCols = Math.max(maxCols, row.size());
                allRows.add(row);
            }
        }

        if (allRows.isEmpty()) {
            throw new FileProcessingException("The uploaded CSV file contains no valid data rows.");
        }

        for (List<String> row : allRows) {
            while (row.size() < maxCols) {
                row.add("");
            }
        }

        int headerRowIdx = findHeaderRowIndex(allRows);
        List<String> headers = new ArrayList<>();
        List<String> rawHeaders = allRows.get(headerRowIdx);
        for (int i = 0; i < rawHeaders.size(); i++) {
            headers.add(rawHeaders.get(i).isBlank() ? "Column " + (i + 1) : rawHeaders.get(i));
        }

        var metadata = StructuredTextHelper.extractContextualMetadata(allRows.subList(0, headerRowIdx));
        if (headerRowIdx > 0) {
            warnings.add("Detected header row at non-empty row #" + (headerRowIdx + 1) + " (skipped banner/title rows above it).");
        }

        List<List<String>> dataRows = new ArrayList<>();
        int repeatedHeadersSkipped = 0;
        for (int i = headerRowIdx + 1; i < allRows.size(); i++) {
            List<String> row = allRows.get(i);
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

        if (repeatedHeadersSkipped > 0) {
            warnings.add("Skipped " + repeatedHeadersSkipped + " repeated header row(s) found inside the file.");
        }

        ParsedTableData result = new ParsedTableData();
        result.setHeaders(headers);
        result.setRows(dataRows);
        result.setContextualMetadata(metadata);
        result.setWarnings(warnings);
        return result;
    }

    private List<String[]> readWithOpenCsv(String content, char delimiter, boolean ignoreQuotations)
            throws IOException, CsvException {
        CSVParser csvParser = new CSVParserBuilder()
                .withSeparator(delimiter)
                .withQuoteChar('"')
                .withIgnoreQuotations(ignoreQuotations)
                .withIgnoreLeadingWhiteSpace(true)
                .build();
        try (CSVReader reader = new CSVReaderBuilder(new StringReader(content))
                .withCSVParser(csvParser)
                .build()) {
            return reader.readAll();
        }
    }

    private DecodedText decodeSmart(byte[] bytes) {
        // UTF-8 BOM
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xEF
                && (bytes[1] & 0xFF) == 0xBB
                && (bytes[2] & 0xFF) == 0xBF) {
            return new DecodedText(new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8), "UTF-8");
        }
        // UTF-16LE BOM (common in Excel "Unicode Text" exports)
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xFE) {
            return new DecodedText(new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16LE), "UTF-16LE");
        }
        // UTF-16BE BOM
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF) {
            return new DecodedText(new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16BE), "UTF-16BE");
        }
        // Strict UTF-8 decoding first
        try {
            CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            return new DecodedText(decoder.decode(ByteBuffer.wrap(bytes)).toString(), "UTF-8");
        } catch (CharacterCodingException ex) {
            // Fall back to Windows-1252 (standard Excel/Windows CSV encoding)
            try {
                Charset cp1252 = Charset.forName("windows-1252");
                return new DecodedText(new String(bytes, cp1252), "Windows-1252");
            } catch (Exception ignored) {
                return new DecodedText(new String(bytes, StandardCharsets.ISO_8859_1), "ISO-8859-1");
            }
        }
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

    /**
     * Consistency-aware delimiter detection across up to 20 sample lines.
     * Prevents a stray comma inside a title banner from overriding the true delimiter.
     */
    private char detectDelimiter(String content) {
        String[] sampleLines = Arrays.stream(content.split("\n"))
                .map(String::trim)
                .filter(l -> !l.isEmpty())
                .limit(20)
                .toArray(String[]::new);

        if (sampleLines.length == 0) {
            return ',';
        }

        char[] candidates = {',', ';', '\t', '|'};
        char best = ',';
        double bestScore = -1;

        for (char c : candidates) {
            int[] counts = new int[sampleLines.length];
            int nonZeroLines = 0;
            int total = 0;
            int consistentPairs = 0;

            for (int i = 0; i < sampleLines.length; i++) {
                counts[i] = countUnquoted(sampleLines[i], c);
                if (counts[i] > 0) {
                    nonZeroLines++;
                    total += counts[i];
                }
            }
            if (nonZeroLines == 0) {
                continue;
            }

            // Compute modal positive count for consistency scoring
            int modeCount = 0;
            int modeFreq = 0;
            for (int cnt : counts) {
                if (cnt <= 0) continue;
                int freq = 0;
                for (int other : counts) {
                    if (other == cnt) freq++;
                }
                if (freq > modeFreq || (freq == modeFreq && cnt > modeCount)) {
                    modeFreq = freq;
                    modeCount = cnt;
                }
            }
            consistentPairs = modeFreq;

            // Favor delimiters that appear consistently with >= 1 occurrence on most lines
            double consistencyRatio = (double) consistentPairs / sampleLines.length;
            double score = (consistentPairs * 100.0) + (consistencyRatio * 50.0) + Math.min(total, 100) * 0.5;
            if (score > bestScore) {
                bestScore = score;
                best = c;
            }
        }

        return best;
    }

    private int countUnquoted(String line, char delimiter) {
        boolean inQuotes = false;
        int count = 0;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                inQuotes = !inQuotes;
            } else if (!inQuotes && ch == delimiter) {
                count++;
            }
        }
        return count;
    }

    private record DecodedText(String text, String charsetName) {
    }
}
