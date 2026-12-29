package com.college.exam.service.parser;

import com.college.exam.exception.FileProcessingException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class PdfDocumentParser {

    private static final int MAX_OCR_PAGES = 50;

    private final ColumnMappingService columnMappingService;
    private final OcrDocumentParser ocrDocumentParser;
    private final PdfTableExtractor pdfTableExtractor;

    @Autowired
    public PdfDocumentParser(ColumnMappingService columnMappingService,
                             OcrDocumentParser ocrDocumentParser,
                             PdfTableExtractor pdfTableExtractor) {
        this.columnMappingService = columnMappingService;
        this.ocrDocumentParser = ocrDocumentParser;
        this.pdfTableExtractor = pdfTableExtractor;
    }

    public PdfDocumentParser(ColumnMappingService columnMappingService, OcrDocumentParser ocrDocumentParser) {
        this(columnMappingService, ocrDocumentParser, new PdfTableExtractor(columnMappingService));
    }

    public ParsedTableData parse(byte[] bytes, int maxRows) {
        try (PDDocument document = PDDocument.load(bytes)) {
            if (document.isEncrypted()) {
                throw new FileProcessingException("The uploaded PDF is password-protected. Please remove encryption and re-upload.");
            }
            int pageCount = document.getNumberOfPages();
            if (pageCount == 0) {
                throw new FileProcessingException("The uploaded PDF contains no pages.");
            }

            // Extract text page-by-page so ALL pages are processed and per-page metadata (like Hall/Block changes) is respected
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);

            List<String> allLines = new ArrayList<>();
            int totalNonWhitespaceChars = 0;
            for (int page = 1; page <= pageCount; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String pageText = stripper.getText(document);
                if (pageText != null) {
                    totalNonWhitespaceChars += pageText.replaceAll("\\s+", "").length();
                    allLines.addAll(Arrays.asList(pageText.split("\\r?\\n")));
                }
            }

            if (totalNonWhitespaceChars >= 20) {
                String rawText = String.join("\n", allLines);
                // Prefer exact vector-grid / coordinate-based table extraction before line-splitting fallbacks
                ParsedTableData positional = pdfTableExtractor.extract(document, pageCount, maxRows, rawText);
                if (positional != null && !positional.getRows().isEmpty()) {
                    if (pageCount > 1) {
                        positional.getWarnings().add("Processed all " + pageCount + " PDF pages.");
                    }
                    return positional;
                }

                ParsedTableData result = parseMultiPageText(document, stripper, pageCount, allLines, maxRows);
                result.setPageCount(pageCount);
                if (pageCount > 1) {
                    result.getWarnings().add("Processed all " + pageCount + " PDF pages.");
                }
                return result;
            }

            // Scanned / image-only PDF -> delegate to Tesseract OCR for all pages (up to MAX_OCR_PAGES)
            int pagesToRender = Math.min(pageCount, MAX_OCR_PAGES);
            PDFRenderer renderer = new PDFRenderer(document);
            List<BufferedImage> renderedImages = new ArrayList<>(pagesToRender);
            for (int page = 0; page < pagesToRender; page++) {
                renderedImages.add(renderer.renderImageWithDPI(page, 250, ImageType.GRAY));
            }

            ParsedTableData ocrResult = ocrDocumentParser.parseImages(renderedImages, maxRows, "scanned PDF");
            ocrResult.setPageCount(pageCount);
            if (pageCount > MAX_OCR_PAGES) {
                ocrResult.getWarnings().add("Scanned PDF has " + pageCount + " pages; OCR processed the first " + MAX_OCR_PAGES + " pages.");
            } else if (pageCount > 1) {
                ocrResult.getWarnings().add("OCR processed all " + pageCount + " scanned PDF pages.");
            }
            return ocrResult;
        } catch (FileProcessingException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new FileProcessingException("Unable to read PDF file. The file may be corrupted or invalid.");
        }
    }

    private ParsedTableData parseMultiPageText(PDDocument document,
                                               PDFTextStripper stripper,
                                               int pageCount,
                                               List<String> allLines,
                                               int maxRows) throws IOException {
        // Parse combined lines first so consistent headers across pages are reused cleanly
        ParsedTableData combined = StructuredTextHelper.parseTextLines(allLines, columnMappingService, maxRows, "PDF");

        // If multi-page AND per-page metadata changes (e.g., Page 1 = Hall H1, Page 2 = Hall H2),
        // merge page-by-page contextual metadata into missing columns of rows from each page.
        if (pageCount > 1 && combined.getHeaders() != null && !combined.getHeaders().isEmpty()) {
            Map<String, Integer> headerMap = columnMappingService.detectMapping(combined.getHeaders());
            boolean hasMetaOverrideOpportunity = !headerMap.containsKey(ColumnMappingService.HALL_NUMBER)
                    || !headerMap.containsKey(ColumnMappingService.EXAM_NAME)
                    || !headerMap.containsKey(ColumnMappingService.EXAM_DATE);

            if (hasMetaOverrideOpportunity) {
                List<List<String>> mergedRows = new ArrayList<>();
                Map<String, String> rollingMeta = new LinkedHashMap<>();
                for (int page = 1; page <= pageCount; page++) {
                    if (mergedRows.size() >= maxRows) {
                        break;
                    }
                    stripper.setStartPage(page);
                    stripper.setEndPage(page);
                    String pageText = stripper.getText(document);
                    if (pageText == null || pageText.isBlank()) {
                        continue;
                    }
                    List<String> pageLines = Arrays.asList(pageText.split("\\r?\\n"));
                    Map<String, String> pageMeta = StructuredTextHelper.extractContextualMetadataFromLines(pageLines);
                    rollingMeta.putAll(pageMeta);
                    ParsedTableData pageData = StructuredTextHelper.parseTextLines(
                            pageLines, columnMappingService, maxRows - mergedRows.size(), "PDF page " + page
                    );
                    for (List<String> r : pageData.getRows()) {
                        mergedRows.add(r);
                    }
                }
                if (!mergedRows.isEmpty() && mergedRows.size() >= combined.getRows().size()) {
                    combined.setRows(mergedRows);
                    combined.setContextualMetadata(rollingMeta);
                }
            }
        }
        return combined;
    }
}
