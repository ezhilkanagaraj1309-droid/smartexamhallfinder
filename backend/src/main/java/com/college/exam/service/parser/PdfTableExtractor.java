package com.college.exam.service.parser;

import com.college.exam.util.NormalizationUtil;
import org.apache.pdfbox.contentstream.PDFGraphicsStreamEngine;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImage;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.springframework.stereotype.Component;

import java.awt.geom.Point2D;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Extracts multi-page tables from text-based PDFs using exact visual layout:
 * 1. Tier 1: Vector grid borders (lines & stroked rectangles) -> exact cell assignment.
 * 2. Tier 2: Coordinate-based column projection (for borderless tables with aligned columns
 *    and wrapped single/multi-line headers or cells).
 * Returns null if the PDF does not appear to contain a positional table so callers can fall back
 * to delimiter/heuristic text parsing (Tier 3).
 */
@Component
public class PdfTableExtractor {

    private static final float COORD_CLUSTER_TOL = 2.0f;
    private static final float CELL_MATCH_TOL = 1.8f;
    private static final int MIN_TABLE_COLUMNS = 3;
    private static final int MIN_HEADER_SCORE = 25;

    private final ColumnMappingService columnMappingService;

    public PdfTableExtractor(ColumnMappingService columnMappingService) {
        this.columnMappingService = columnMappingService;
    }

    public ParsedTableData extract(PDDocument document, int pageCount, int maxRows, String rawText) throws IOException {
        List<String> establishedHeaders = null;
        List<List<String>> allRows = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        int repeatedHeadersSkipped = 0;
        int gridPages = 0;
        int coordPages = 0;
        boolean reachedMax = false;

        for (int pageNum = 1; pageNum <= pageCount; pageNum++) {
            if (allRows.size() >= maxRows) {
                reachedMax = true;
                break;
            }
            PDPage page = document.getPage(pageNum - 1);
            List<WordChunk> words = extractWordChunks(document, pageNum);
            if (words.isEmpty()) {
                continue;
            }

            // Tier 1: Vector grid table extraction
            List<List<String>> pageGridRows = extractViaVectorGrid(page, words);
            boolean usedGrid = false;
            if (pageGridRows != null && pageGridRows.size() >= 1) {
                usedGrid = true;
                gridPages++;
            } else {
                // Tier 2: Coordinate-based column extraction (borderless tables)
                List<List<String>> coordRows = extractViaCoordinates(words, establishedHeaders);
                if (coordRows != null && !coordRows.isEmpty()) {
                    pageGridRows = coordRows;
                    coordPages++;
                }
            }

            if (pageGridRows == null || pageGridRows.isEmpty()) {
                continue;
            }

            int pageCols = pageGridRows.get(0).size();
            int headerIdx = findHeaderRowIndex(pageGridRows);

            if (headerIdx >= 0) {
                List<String> pageHeaders = normalizeHeaderCells(pageGridRows.get(headerIdx));
                if (establishedHeaders == null) {
                    establishedHeaders = pageHeaders;
                } else if (columnMappingService.looksLikeRepeatedHeader(pageHeaders, establishedHeaders)
                        || pageHeaders.size() == establishedHeaders.size()) {
                    repeatedHeadersSkipped++;
                }
                for (int r = headerIdx + 1; r < pageGridRows.size(); r++) {
                    if (allRows.size() >= maxRows) {
                        reachedMax = true;
                        break;
                    }
                    List<String> row = normalizeRowCells(pageGridRows.get(r), establishedHeaders.size());
                    if (isBlankRow(row)) {
                        continue;
                    }
                    if (columnMappingService.looksLikeRepeatedHeader(row, establishedHeaders)) {
                        repeatedHeadersSkipped++;
                        continue;
                    }
                    allRows.add(row);
                }
            } else if (establishedHeaders != null && pageCols == establishedHeaders.size()) {
                // Continuation page without repeated header
                for (List<String> rawRow : pageGridRows) {
                    if (allRows.size() >= maxRows) {
                        reachedMax = true;
                        break;
                    }
                    List<String> row = normalizeRowCells(rawRow, establishedHeaders.size());
                    if (isBlankRow(row) || columnMappingService.looksLikeRepeatedHeader(row, establishedHeaders)) {
                        continue;
                    }
                    allRows.add(row);
                }
            } else if (!usedGrid) {
                // Ignore non-table pages
                continue;
            }
        }

        if (establishedHeaders == null || allRows.isEmpty()) {
            return null;
        }

        // Guard: ensure at least core exam fields look mapped before accepting positional parse over delimiter parse
        Map<String, Integer> detected = columnMappingService.detectMapping(establishedHeaders);
        if (detected.size() < 2) {
            return null;
        }

        ParsedTableData result = new ParsedTableData();
        result.setHeaders(establishedHeaders);
        result.setRows(allRows);
        result.setPageCount(pageCount);
        result.setRawExtractedText(rawText);

        if (gridPages > 0 && coordPages == 0) {
            result.getWarnings().add("Extracted table structure using PDF cell borders across " + gridPages + " page(s).");
        } else if (coordPages > 0) {
            result.getWarnings().add("Extracted table structure using PDF column coordinates.");
        }
        if (repeatedHeadersSkipped > 0) {
            result.getWarnings().add("Skipped " + repeatedHeadersSkipped + " repeated table header row(s) across pages.");
        }
        if (reachedMax) {
            result.getWarnings().add("Reached maximum preview row limit (" + maxRows + ").");
        }
        result.getWarnings().addAll(warnings);
        return result;
    }

    private int findHeaderRowIndex(List<List<String>> rows) {
        int bestIdx = -1;
        int bestScore = 0;
        int limit = Math.min(rows.size(), 4);
        for (int i = 0; i < limit; i++) {
            List<String> row = rows.get(i);
            int score = columnMappingService.scoreHeaderRow(row);
            if (score > bestScore) {
                bestScore = score;
                bestIdx = i;
            }
        }
        return bestScore >= MIN_HEADER_SCORE ? bestIdx : -1;
    }

    // =========================================================================
    // TIER 1: VECTOR GRID EXTRACTION
    // =========================================================================

    private List<List<String>> extractViaVectorGrid(PDPage page, List<WordChunk> words) throws IOException {
        LineCollector collector = new LineCollector(page);
        collector.processPage(page);

        PDRectangle box = page.getCropBox() != null ? page.getCropBox() : page.getMediaBox();
        int rotation = page.getRotation();

        List<Segment> vSegs = new ArrayList<>();
        List<Segment> hSegs = new ArrayList<>();

        for (Segment s : collector.vSegments) {
            vSegs.add(toTopDown(s, box, rotation));
        }
        for (Segment s : collector.hSegments) {
            hSegs.add(toTopDown(s, box, rotation));
        }

        if (vSegs.size() < MIN_TABLE_COLUMNS + 1 || hSegs.size() < 3) {
            return null;
        }

        // Group vertical lines by X coordinate and compute covered Y span per cluster
        List<Cluster> xClusters = clusterLinesByCoord(vSegs, true);
        if (xClusters.size() < MIN_TABLE_COLUMNS + 1) {
            return null;
        }
        float maxVSpan = xClusters.stream().map(Cluster::span).max(Float::compare).orElse(0f);
        if (maxVSpan < 25f) {
            return null;
        }
        List<Cluster> tableXClusters = xClusters.stream()
                .filter(c -> c.span() >= Math.max(25f, maxVSpan * 0.45f))
                .sorted(Comparator.comparingDouble(c -> c.coord))
                .toList();
        if (tableXClusters.size() < MIN_TABLE_COLUMNS + 1) {
            return null;
        }

        // Merge any duplicate X positions that landed slightly apart
        List<Float> colXs = mergeCoords(tableXClusters.stream().map(c -> c.coord).toList(), COORD_CLUSTER_TOL * 1.5f);
        if (colXs.size() < MIN_TABLE_COLUMNS + 1) {
            return null;
        }

        float tableLeft = colXs.get(0);
        float tableRight = colXs.get(colXs.size() - 1);
        float tableWidth = tableRight - tableLeft;
        if (tableWidth < 50f) {
            return null;
        }

        // Group horizontal lines inside the table X span
        List<Segment> tableHSegs = hSegs.stream()
                .filter(s -> s.end >= tableLeft - 4f && s.start <= tableRight + 4f)
                .toList();
        List<Cluster> yClusters = clusterLinesByCoord(tableHSegs, false);
        List<Cluster> tableYClusters = yClusters.stream()
                .filter(c -> c.span() >= tableWidth * 0.45f)
                .sorted(Comparator.comparingDouble(c -> c.coord))
                .toList();
        List<Float> rowYs = mergeCoords(tableYClusters.stream().map(c -> c.coord).toList(), COORD_CLUSTER_TOL * 1.5f);
        if (rowYs.size() < 2) {
            return null;
        }

        int numCols = colXs.size() - 1;
        int numRows = rowYs.size() - 1;

        float gridTop = rowYs.get(0);
        float gridBottom = rowYs.get(rowYs.size() - 1);

        // Sanity check: confirm text chunks actually sit inside this detected grid coordinate space
        long insideCount = 0;
        for (WordChunk w : words) {
            if (w.xCenter() >= tableLeft - CELL_MATCH_TOL && w.xCenter() <= tableRight + CELL_MATCH_TOL
                    && w.yCenter() >= gridTop - CELL_MATCH_TOL && w.yCenter() <= gridBottom + CELL_MATCH_TOL) {
                insideCount++;
            }
        }
        if (insideCount < Math.max(4, (long) (words.size() * 0.25))) {
            return null;
        }

        // Allocate cell buckets
        List<List<List<WordChunk>>> cells = new ArrayList<>(numRows);
        for (int r = 0; r < numRows; r++) {
            List<List<WordChunk>> row = new ArrayList<>(numCols);
            for (int c = 0; c < numCols; c++) {
                row.add(new ArrayList<>());
            }
            cells.add(row);
        }

        // Assign every word chunk to its exact enclosing grid cell
        for (WordChunk w : words) {
            int colIdx = findInterval(colXs, w.xCenter(), CELL_MATCH_TOL);
            int rowIdx = findInterval(rowYs, w.yCenter(), CELL_MATCH_TOL);
            if (colIdx >= 0 && rowIdx >= 0) {
                cells.get(rowIdx).get(colIdx).add(w);
            }
        }

        List<List<String>> table = new ArrayList<>(numRows);
        for (int r = 0; r < numRows; r++) {
            List<String> rowValues = new ArrayList<>(numCols);
            for (int c = 0; c < numCols; c++) {
                rowValues.add(joinCellWords(cells.get(r).get(c)));
            }
            if (!isBlankRow(rowValues)) {
                table.add(rowValues);
            }
        }
        return table;
    }

    private Segment toTopDown(Segment pdfSeg, PDRectangle box, int rotation) {
        if (rotation == 90) {
            // PDF (x, y) rotated 90 CW -> top-down depends on cropBox
            float h = box.getWidth();
            if (pdfSeg.vertical) {
                return new Segment(false, pdfSeg.coord - box.getLowerLeftX(),
                        h - (pdfSeg.end - box.getLowerLeftY()), h - (pdfSeg.start - box.getLowerLeftY()));
            }
            return new Segment(true, h - (pdfSeg.coord - box.getLowerLeftY()),
                    pdfSeg.start - box.getLowerLeftX(), pdfSeg.end - box.getLowerLeftX());
        }
        // Standard unrotated page: yTopDown = upperRightY - yPdf
        float upperY = box.getUpperRightY();
        if (pdfSeg.vertical) {
            float y1 = upperY - pdfSeg.end;
            float y2 = upperY - pdfSeg.start;
            return new Segment(true, pdfSeg.coord - box.getLowerLeftX(), Math.min(y1, y2), Math.max(y1, y2));
        } else {
            float yTd = upperY - pdfSeg.coord;
            return new Segment(false, yTd, pdfSeg.start - box.getLowerLeftX(), pdfSeg.end - box.getLowerLeftX());
        }
    }

    // =========================================================================
    // TIER 2: COORDINATE-BASED BORDERLESS TABLE EXTRACTION
    // =========================================================================

    private List<List<String>> extractViaCoordinates(List<WordChunk> words, List<String> establishedHeaders) {
        List<VisualLine> lines = clusterIntoVisualLines(words);
        if (lines.size() < 2) {
            return null;
        }

        // Find header band (1 or 2 consecutive visual lines) using X-projection column clustering
        int bestHeaderStart = -1;
        int bestHeaderEnd = -1;
        int bestScore = 0;
        List<ColumnBand> bestBands = null;

        int searchLimit = Math.min(lines.size(), 15);
        for (int start = 0; start < searchLimit; start++) {
            for (int span = 1; span <= 2 && start + span <= lines.size(); span++) {
                List<WordChunk> bandWords = new ArrayList<>();
                for (int k = start; k < start + span; k++) {
                    bandWords.addAll(lines.get(k).words);
                }
                List<ColumnBand> bands = buildColumnBandsFromProjection(bandWords, lines.subList(start + span, lines.size()));
                if (bands.size() < MIN_TABLE_COLUMNS) {
                    continue;
                }
                List<String> candidateHeaders = extractRowByBands(bandWords, bands);
                int score = columnMappingService.scoreHeaderRow(candidateHeaders);
                // Prefer tighter single-line header on tie unless 2nd line boosts mapping score
                if (score > bestScore || (score == bestScore && span == 1 && bestHeaderEnd - bestHeaderStart > 0)) {
                    bestScore = score;
                    bestHeaderStart = start;
                    bestHeaderEnd = start + span - 1;
                    bestBands = bands;
                }
            }
        }

        if (bestHeaderStart < 0 || bestScore < MIN_HEADER_SCORE || bestBands == null) {
            return null;
        }

        List<WordChunk> headerWords = new ArrayList<>();
        for (int k = bestHeaderStart; k <= bestHeaderEnd; k++) {
            headerWords.addAll(lines.get(k).words);
        }
        List<String> headers = extractRowByBands(headerWords, bestBands);

        // Build rows from remaining lines, merging wrapped sparse lines into nearest anchor row
        List<VisualLine> bodyLines = lines.subList(bestHeaderEnd + 1, lines.size());
        if (bodyLines.isEmpty()) {
            return null;
        }

        List<List<String>> result = new ArrayList<>();
        result.add(headers);

        List<List<WordChunk>> rowBuckets = new ArrayList<>();
        int numCols = bestBands.size();
        int minAnchorCols = Math.max(3, (int) Math.ceil(numCols * 0.45));

        List<VisualLine> pendingAbove = new ArrayList<>();
        for (VisualLine vl : bodyLines) {
            String fullLine = joinCellWords(vl.words);
            if (StructuredTextHelper.isLikelyFooterOrSeparator(fullLine)) {
                continue;
            }
            if (fullLine.toLowerCase().contains("fictional test data") && fullLine.toLowerCase().contains("page ")) {
                continue;
            }
            int populatedCols = countPopulatedCols(vl.words, bestBands);
            if (populatedCols >= minAnchorCols) {
                List<WordChunk> bucket = new ArrayList<>();
                for (VisualLine above : pendingAbove) {
                    bucket.addAll(above.words);
                }
                pendingAbove.clear();
                bucket.addAll(vl.words);
                rowBuckets.add(bucket);
            } else {
                // Sparse wrapped line (e.g., "Database Management" above row center or "Systems" below)
                if (!rowBuckets.isEmpty() && pendingAbove.isEmpty()) {
                    // Decide whether it belongs below the previous row or above the next row by vertical gap
                    VisualLine prevLine = findLastLineInBucket(rowBuckets.get(rowBuckets.size() - 1));
                    float gapToPrev = vl.yCenter - prevLine.yCenter;
                    if (gapToPrev <= Math.max(6f, vl.avgHeight * 2.2f)) {
                        rowBuckets.get(rowBuckets.size() - 1).addAll(vl.words);
                    } else {
                        pendingAbove.add(vl);
                    }
                } else {
                    pendingAbove.add(vl);
                }
            }
        }

        for (List<WordChunk> bucket : rowBuckets) {
            List<String> row = extractRowByBands(bucket, bestBands);
            if (!isBlankRow(row)) {
                result.add(row);
            }
        }
        return result.size() >= 2 ? result : null;
    }

    private List<ColumnBand> buildColumnBandsFromProjection(List<WordChunk> headerWords, List<VisualLine> bodyLines) {
        // Project X intervals of both header words and body words onto horizontal bins to find whitespace valleys
        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        List<WordChunk> all = new ArrayList<>(headerWords);
        int sampleLines = Math.min(bodyLines.size(), 40);
        for (int i = 0; i < sampleLines; i++) {
            all.addAll(bodyLines.get(i).words);
        }
        for (WordChunk w : all) {
            minX = Math.min(minX, w.xStart);
            maxX = Math.max(maxX, w.xEnd);
        }
        if (maxX <= minX) {
            return List.of();
        }

        // Only count words inside actual data lines (skip full-width footers)
        int bins = Math.min(2000, Math.max(100, (int) Math.ceil((maxX - minX) * 2)));
        float binSize = (maxX - minX) / bins;
        int[] headerHist = new int[bins];
        int[] totalHist = new int[bins];

        for (WordChunk w : headerWords) {
            int b0 = Math.max(0, (int) ((w.xStart - minX) / binSize));
            int b1 = Math.min(bins - 1, (int) ((w.xEnd - minX) / binSize));
            for (int b = b0; b <= b1; b++) {
                headerHist[b]++;
                totalHist[b]++;
            }
        }
        for (int i = 0; i < sampleLines; i++) {
            VisualLine vl = bodyLines.get(i);
            if (vl.words.size() < 4) continue;
            for (WordChunk w : vl.words) {
                int b0 = Math.max(0, (int) ((w.xStart - minX) / binSize));
                int b1 = Math.min(bins - 1, (int) ((w.xEnd - minX) / binSize));
                for (int b = b0; b <= b1; b++) {
                    totalHist[b]++;
                }
            }
        }

        // Identify occupied column runs separated by empty valleys of >= 5pt
        int minGapBins = Math.max(3, (int) Math.ceil(5.0f / binSize));
        List<ColumnBand> bands = new ArrayList<>();
        int b = 0;
        while (b < bins) {
            while (b < bins && totalHist[b] == 0) b++;
            if (b >= bins) break;
            int runStart = b;
            int emptyRun = 0;
            int runEnd = b;
            while (b < bins) {
                if (totalHist[b] > 0) {
                    runEnd = b;
                    emptyRun = 0;
                } else {
                    emptyRun++;
                    if (emptyRun >= minGapBins) break;
                }
                b++;
            }
            float x0 = minX + runStart * binSize;
            float x1 = minX + (runEnd + 1) * binSize;
            if (x1 - x0 >= 3f) {
                bands.add(new ColumnBand(x0, x1));
            }
        }

        // Expand boundaries to midpoints between adjacent bands so every word snaps cleanly
        List<ColumnBand> expanded = new ArrayList<>(bands.size());
        for (int i = 0; i < bands.size(); i++) {
            float left = i == 0 ? bands.get(i).x0 - 4f : (bands.get(i - 1).x1 + bands.get(i).x0) / 2f;
            float right = i == bands.size() - 1 ? bands.get(i).x1 + 4f : (bands.get(i).x1 + bands.get(i + 1).x0) / 2f;
            expanded.add(new ColumnBand(left, right));
        }
        return expanded;
    }

    private List<String> extractRowByBands(List<WordChunk> words, List<ColumnBand> bands) {
        List<List<WordChunk>> cols = new ArrayList<>(bands.size());
        for (int i = 0; i < bands.size(); i++) {
            cols.add(new ArrayList<>());
        }
        for (WordChunk w : words) {
            float xc = w.xCenter();
            for (int i = 0; i < bands.size(); i++) {
                ColumnBand b = bands.get(i);
                if (xc >= b.x0 && xc <= b.x1) {
                    cols.get(i).add(w);
                    break;
                }
            }
        }
        List<String> row = new ArrayList<>(bands.size());
        for (List<WordChunk> c : cols) {
            row.add(joinCellWords(c));
        }
        return row;
    }

    private int countPopulatedCols(List<WordChunk> words, List<ColumnBand> bands) {
        boolean[] seen = new boolean[bands.size()];
        int count = 0;
        for (WordChunk w : words) {
            float xc = w.xCenter();
            for (int i = 0; i < bands.size(); i++) {
                if (!seen[i] && xc >= bands.get(i).x0 && xc <= bands.get(i).x1) {
                    seen[i] = true;
                    count++;
                    break;
                }
            }
        }
        return count;
    }

    private VisualLine findLastLineInBucket(List<WordChunk> words) {
        float maxY = -Float.MAX_VALUE;
        float sumH = 0f;
        for (WordChunk w : words) {
            maxY = Math.max(maxY, w.yBaseline);
            sumH += w.height;
        }
        return new VisualLine(maxY, sumH / Math.max(1, words.size()), words);
    }

    private List<VisualLine> clusterIntoVisualLines(List<WordChunk> words) {
        List<WordChunk> sorted = new ArrayList<>(words);
        sorted.sort(Comparator.comparingDouble((WordChunk w) -> w.yBaseline).thenComparingDouble(w -> w.xStart));
        List<VisualLine> lines = new ArrayList<>();
        for (WordChunk w : sorted) {
            VisualLine target = null;
            for (int i = lines.size() - 1; i >= Math.max(0, lines.size() - 3); i--) {
                VisualLine vl = lines.get(i);
                float tol = Math.max(2.0f, Math.min(vl.avgHeight, w.height) * 0.65f);
                if (Math.abs(vl.yCenter - w.yBaseline) <= tol) {
                    target = vl;
                    break;
                }
            }
            if (target == null) {
                List<WordChunk> list = new ArrayList<>();
                list.add(w);
                lines.add(new VisualLine(w.yBaseline, w.height, list));
            } else {
                int n = target.words.size();
                target.yCenter = (target.yCenter * n + w.yBaseline) / (n + 1);
                target.avgHeight = (target.avgHeight * n + w.height) / (n + 1);
                target.words.add(w);
            }
        }
        lines.sort(Comparator.comparingDouble(l -> l.yCenter));
        return lines;
    }

    // =========================================================================
    // WORD EXTRACTION (SPLITS WIDE GAPS SO ADJACENT COLUMNS NEVER MERGE)
    // =========================================================================

    private List<WordChunk> extractWordChunks(PDDocument document, int pageNum) throws IOException {
        List<WordChunk> chunks = new ArrayList<>();
        PDFTextStripper stripper = new PDFTextStripper() {
            @Override
            protected void writeString(String text, List<TextPosition> textPositions) throws IOException {
                if (textPositions == null || textPositions.isEmpty()) {
                    return;
                }
                StringBuilder buf = new StringBuilder();
                float wStart = 0f;
                float wEnd = 0f;
                float wY = 0f;
                float wH = 0f;
                int wCount = 0;
                TextPosition prev = null;

                for (TextPosition tp : textPositions) {
                    String ch = tp.getUnicode();
                    if (ch == null || ch.isEmpty()) {
                        continue;
                    }
                    boolean isSpace = ch.trim().isEmpty();
                    boolean wideGap = false;
                    if (prev != null && !isSpace) {
                        float gap = tp.getXDirAdj() - (prev.getXDirAdj() + prev.getWidthDirAdj());
                        float spaceW = Math.max(1.5f, prev.getWidthOfSpace());
                        float h = Math.max(3f, prev.getHeightDir());
                        // Break into separate word chunks on spaces or wide column gaps
                        if (gap > Math.max(spaceW * 0.65f, h * 0.45f) || Math.abs(tp.getYDirAdj() - prev.getYDirAdj()) > h * 0.8f) {
                            wideGap = true;
                        }
                    }

                    if (isSpace || wideGap) {
                        if (buf.length() > 0) {
                            chunks.add(new WordChunk(buf.toString(), wStart, wEnd, wY / wCount, wH / wCount));
                            buf.setLength(0);
                            wCount = 0;
                            wY = 0f;
                            wH = 0f;
                        }
                        if (isSpace) {
                            prev = tp;
                            continue;
                        }
                    }

                    float x0 = tp.getXDirAdj();
                    float x1 = x0 + Math.max(0f, tp.getWidthDirAdj());
                    if (buf.length() == 0) {
                        wStart = x0;
                        wEnd = x1;
                    } else {
                        wEnd = Math.max(wEnd, x1);
                    }
                    wY += tp.getYDirAdj();
                    wH += Math.max(1f, tp.getHeightDir());
                    wCount++;
                    buf.append(ch);
                    prev = tp;
                }

                if (buf.length() > 0) {
                    chunks.add(new WordChunk(buf.toString(), wStart, wEnd, wY / wCount, wH / wCount));
                }
            }
        };
        stripper.setSortByPosition(true);
        stripper.setStartPage(pageNum);
        stripper.setEndPage(pageNum);
        stripper.writeText(document, Writer.nullWriter());
        return chunks;
    }

    private String joinCellWords(List<WordChunk> words) {
        if (words == null || words.isEmpty()) {
            return "";
        }
        List<WordChunk> sorted = new ArrayList<>(words);
        sorted.sort(Comparator.comparingDouble((WordChunk w) -> w.yBaseline).thenComparingDouble(w -> w.xStart));

        List<List<WordChunk>> lines = new ArrayList<>();
        for (WordChunk w : sorted) {
            if (lines.isEmpty()) {
                List<WordChunk> first = new ArrayList<>();
                first.add(w);
                lines.add(first);
            } else {
                List<WordChunk> last = lines.get(lines.size() - 1);
                float lastY = last.get(0).yBaseline;
                float tol = Math.max(2.0f, Math.min(last.get(0).height, w.height) * 0.7f);
                if (Math.abs(w.yBaseline - lastY) <= tol) {
                    last.add(w);
                } else {
                    List<WordChunk> next = new ArrayList<>();
                    next.add(w);
                    lines.add(next);
                }
            }
        }

        StringBuilder out = new StringBuilder();
        for (List<WordChunk> line : lines) {
            line.sort(Comparator.comparingDouble(w -> w.xStart));
            for (WordChunk w : line) {
                if (out.length() > 0) {
                    out.append(' ');
                }
                out.append(w.text);
            }
        }
        String cleaned = NormalizationUtil.cleanText(out.toString());
        return cleaned != null ? cleaned : "";
    }

    // =========================================================================
    // GEOMETRY & NORMALIZATION HELPERS
    // =========================================================================

    private List<Cluster> clusterLinesByCoord(List<Segment> segments, boolean vertical) {
        List<Segment> sorted = new ArrayList<>(segments);
        sorted.sort(Comparator.comparingDouble(s -> s.coord));
        List<Cluster> clusters = new ArrayList<>();
        for (Segment s : sorted) {
            Cluster last = clusters.isEmpty() ? null : clusters.get(clusters.size() - 1);
            if (last != null && Math.abs(s.coord - last.coord) <= COORD_CLUSTER_TOL) {
                last.add(s);
            } else {
                clusters.add(new Cluster(s));
            }
        }
        return clusters;
    }

    private List<Float> mergeCoords(List<Float> sortedCoords, float tol) {
        List<Float> merged = new ArrayList<>();
        for (float c : sortedCoords) {
            if (merged.isEmpty() || c - merged.get(merged.size() - 1) > tol) {
                merged.add(c);
            } else {
                int lastIdx = merged.size() - 1;
                merged.set(lastIdx, (merged.get(lastIdx) + c) / 2f);
            }
        }
        return merged;
    }

    private int findInterval(List<Float> boundaries, float value, float tol) {
        if (boundaries.size() < 2) {
            return -1;
        }
        if (value < boundaries.get(0) - tol || value > boundaries.get(boundaries.size() - 1) + tol) {
            return -1;
        }
        for (int i = 0; i < boundaries.size() - 1; i++) {
            if (value >= boundaries.get(i) - (i == 0 ? tol : 0f)
                    && value <= boundaries.get(i + 1) + (i == boundaries.size() - 2 ? tol : 0f)) {
                return i;
            }
        }
        return -1;
    }

    private List<String> normalizeHeaderCells(List<String> header) {
        return header.stream()
                .map(s -> {
                    String c = NormalizationUtil.cleanText(s);
                    return c != null ? c : "";
                })
                .toList();
    }

    private List<String> normalizeRowCells(List<String> row, int targetSize) {
        List<String> out = new ArrayList<>(targetSize);
        for (int i = 0; i < targetSize; i++) {
            String v = i < row.size() ? NormalizationUtil.cleanText(row.get(i)) : null;
            out.add(v != null ? v : "");
        }
        return out;
    }

    private boolean isBlankRow(List<String> row) {
        for (String cell : row) {
            if (cell != null && !cell.isBlank()) {
                return false;
            }
        }
        return true;
    }

    // =========================================================================
    // GRAPHICS ENGINE: COLLECTS STROKED TABLE LINES & THIN LINE RECTANGLES
    // =========================================================================

    private static class LineCollector extends PDFGraphicsStreamEngine {
        final List<Segment> vSegments = new ArrayList<>();
        final List<Segment> hSegments = new ArrayList<>();
        private final List<Segment> pendingLines = new ArrayList<>();
        private final List<RectCandidate> pendingRects = new ArrayList<>();
        private float curX, curY, startX, startY;

        LineCollector(PDPage page) {
            super(page);
        }

        private Point2D.Float pt(float x, float y) {
            // PDFBox 2.0 PDFGraphicsStreamEngine already applies the CTM before invoking
            // appendRectangle/moveTo/lineTo/curveTo; transforming again would double-apply it.
            return new Point2D.Float(x, y);
        }

        @Override
        public void appendRectangle(Point2D p0, Point2D p1, Point2D p2, Point2D p3) {
            Point2D.Float t0 = pt((float) p0.getX(), (float) p0.getY());
            Point2D.Float t1 = pt((float) p1.getX(), (float) p1.getY());
            Point2D.Float t2 = pt((float) p2.getX(), (float) p2.getY());
            Point2D.Float t3 = pt((float) p3.getX(), (float) p3.getY());
            pendingRects.add(new RectCandidate(t0, t1, t2, t3));
        }

        @Override
        public void drawImage(PDImage pdImage) {
        }

        @Override
        public void clip(int windingRule) {
        }

        @Override
        public void moveTo(float x, float y) {
            curX = x;
            curY = y;
            startX = x;
            startY = y;
        }

        @Override
        public void lineTo(float x, float y) {
            addPendingLine(curX, curY, x, y);
            curX = x;
            curY = y;
        }

        @Override
        public void curveTo(float x1, float y1, float x2, float y2, float x3, float y3) {
            curX = x3;
            curY = y3;
        }

        @Override
        public Point2D getCurrentPoint() {
            return new Point2D.Float(curX, curY);
        }

        @Override
        public void closePath() {
            addPendingLine(curX, curY, startX, startY);
            curX = startX;
            curY = startY;
        }

        @Override
        public void endPath() {
            pendingLines.clear();
            pendingRects.clear();
        }

        @Override
        public void strokePath() {
            flushLines();
            for (RectCandidate rc : pendingRects) {
                addRectEdges(rc);
            }
            pendingRects.clear();
        }

        @Override
        public void fillPath(int windingRule) {
            // Only thin filled rectangles act as drawn borders; ignore wide row shading rectangles
            for (RectCandidate rc : pendingRects) {
                float minX = Math.min(Math.min(rc.t0.x, rc.t1.x), Math.min(rc.t2.x, rc.t3.x));
                float maxX = Math.max(Math.max(rc.t0.x, rc.t1.x), Math.max(rc.t2.x, rc.t3.x));
                float minY = Math.min(Math.min(rc.t0.y, rc.t1.y), Math.min(rc.t2.y, rc.t3.y));
                float maxY = Math.max(Math.max(rc.t0.y, rc.t1.y), Math.max(rc.t2.y, rc.t3.y));
                float w = maxX - minX;
                float h = maxY - minY;
                if (w <= 2.5f && h >= 10f) {
                    vSegments.add(new Segment(true, (minX + maxX) / 2f, minY, maxY));
                } else if (h <= 2.5f && w >= 10f) {
                    hSegments.add(new Segment(false, (minY + maxY) / 2f, minX, maxX));
                }
            }
            pendingLines.clear();
            pendingRects.clear();
        }

        @Override
        public void fillAndStrokePath(int windingRule) {
            strokePath();
        }

        @Override
        public void shadingFill(COSName shadingName) {
        }

        private void addPendingLine(float x0, float y0, float x1, float y1) {
            Point2D.Float a = pt(x0, y0);
            Point2D.Float b = pt(x1, y1);
            if (Math.abs(a.x - b.x) <= 0.8f && Math.abs(a.y - b.y) >= 8f) {
                pendingLines.add(new Segment(true, (a.x + b.x) / 2f, Math.min(a.y, b.y), Math.max(a.y, b.y)));
            } else if (Math.abs(a.y - b.y) <= 0.8f && Math.abs(a.x - b.x) >= 8f) {
                pendingLines.add(new Segment(false, (a.y + b.y) / 2f, Math.min(a.x, b.x), Math.max(a.x, b.x)));
            }
        }

        private void addRectEdges(RectCandidate rc) {
            addEdge(rc.t0, rc.t1);
            addEdge(rc.t1, rc.t2);
            addEdge(rc.t2, rc.t3);
            addEdge(rc.t3, rc.t0);
        }

        private void addEdge(Point2D.Float a, Point2D.Float b) {
            if (Math.abs(a.x - b.x) <= 0.8f && Math.abs(a.y - b.y) >= 8f) {
                vSegments.add(new Segment(true, (a.x + b.x) / 2f, Math.min(a.y, b.y), Math.max(a.y, b.y)));
            } else if (Math.abs(a.y - b.y) <= 0.8f && Math.abs(a.x - b.x) >= 8f) {
                hSegments.add(new Segment(false, (a.y + b.y) / 2f, Math.min(a.x, b.x), Math.max(a.x, b.x)));
            }
        }

        private void flushLines() {
            for (Segment s : pendingLines) {
                if (s.vertical) vSegments.add(s);
                else hSegments.add(s);
            }
            pendingLines.clear();
        }
    }

    private record RectCandidate(Point2D.Float t0, Point2D.Float t1, Point2D.Float t2, Point2D.Float t3) {
    }

    private record Segment(boolean vertical, float coord, float start, float end) {
    }

    private static class Cluster {
        float coord;
        int count;
        float minStart;
        float maxEnd;

        Cluster(Segment first) {
            this.coord = first.coord;
            this.count = 1;
            this.minStart = first.start;
            this.maxEnd = first.end;
        }

        void add(Segment s) {
            this.coord = (this.coord * this.count + s.coord) / (this.count + 1);
            this.count++;
            this.minStart = Math.min(this.minStart, s.start);
            this.maxEnd = Math.max(this.maxEnd, s.end);
        }

        float span() {
            return Math.max(0f, maxEnd - minStart);
        }
    }

    private record WordChunk(String text, float xStart, float xEnd, float yBaseline, float height) {
        float xCenter() {
            return (xStart + xEnd) / 2f;
        }

        float yCenter() {
            return yBaseline - height * 0.35f;
        }
    }

    private static class VisualLine {
        float yCenter;
        float avgHeight;
        final List<WordChunk> words;

        VisualLine(float yCenter, float avgHeight, List<WordChunk> words) {
            this.yCenter = yCenter;
            this.avgHeight = avgHeight;
            this.words = words;
        }
    }

    private record ColumnBand(float x0, float x1) {
    }
}
