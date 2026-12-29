package com.college.exam.service.parser;

import com.college.exam.config.AppProperties;
import com.college.exam.exception.FileProcessingException;
import net.sourceforge.tess4j.ITessAPI;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import net.sourceforge.tess4j.Word;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Component
public class OcrDocumentParser {

    private static final Logger log = LoggerFactory.getLogger(OcrDocumentParser.class);

    private static final List<String> COMMON_TESSDATA_DIRS = List.of(
            "C:\\Program Files\\Tesseract-OCR\\tessdata",
            "C:\\Program Files (x86)\\Tesseract-OCR\\tessdata",
            "/usr/share/tesseract-ocr/5/tessdata",
            "/usr/share/tesseract-ocr/4.00/tessdata",
            "/usr/share/tessdata",
            "/opt/homebrew/share/tessdata"
    );

    private final AppProperties appProperties;
    private final ColumnMappingService columnMappingService;

    public OcrDocumentParser(AppProperties appProperties, ColumnMappingService columnMappingService) {
        this.appProperties = appProperties;
        this.columnMappingService = columnMappingService;
    }

    public ParsedTableData parseImageBytes(byte[] bytes, int maxRows) {
        BufferedImage image;
        try {
            image = ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException ex) {
            throw new FileProcessingException("Unable to decode the uploaded image file.");
        }
        if (image == null) {
            throw new FileProcessingException("Uploaded image file could not be read. Please upload a valid JPG or PNG image.");
        }
        return parseImages(List.of(image), maxRows, "image");
    }

    public ParsedTableData parseImages(List<BufferedImage> images, int maxRows, String sourceLabel) {
        String language = appProperties.getOcr().getLanguage() != null && !appProperties.getOcr().getLanguage().isBlank()
                ? appProperties.getOcr().getLanguage().trim()
                : "eng";
        Path tessdataDir = resolveTessdataDirectory(language);

        try {
            Tesseract tesseract = new Tesseract();
            tesseract.setDatapath(tessdataDir.toAbsolutePath().toString());
            tesseract.setLanguage(language);
            tesseract.setPageSegMode(6); // Assume uniform block of text/table

            List<String> allLines = new ArrayList<>();
            List<Double> confidences = new ArrayList<>();

            for (BufferedImage img : images) {
                String text = tesseract.doOCR(img);
                if (text != null && !text.isBlank()) {
                    allLines.addAll(Arrays.asList(text.split("\\r?\\n")));
                }
                try {
                    List<Word> words = tesseract.getWords(img, ITessAPI.TessPageIteratorLevel.RIL_WORD);
                    if (words != null) {
                        for (Word word : words) {
                            if (word.getConfidence() >= 0) {
                                confidences.add((double) word.getConfidence());
                            }
                        }
                    }
                } catch (Throwable ignored) {
                    // Confidence API unavailable in some builds; continue with extracted text
                }
            }

            ParsedTableData result = StructuredTextHelper.parseTextLines(allLines, columnMappingService, maxRows, sourceLabel);
            result.setOcrUsed(true);

            if (!confidences.isEmpty()) {
                double avg = confidences.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
                double rounded = Math.round(avg * 10.0) / 10.0;
                result.setAverageOcrConfidence(rounded);

                List<Double> rowConfs = new ArrayList<>();
                for (int i = 0; i < result.getRows().size(); i++) {
                    rowConfs.add(rounded);
                }
                result.setRowConfidences(rowConfs);

                if (rounded < appProperties.getOcr().getMinConfidence()) {
                    result.getWarnings().add(
                            "OCR confidence is low (" + rounded + "%). Every extracted row must be manually verified before importing."
                    );
                } else {
                    result.getWarnings().add(
                            "OCR extracted text with ~" + rounded + "% average confidence. Please review all values carefully before confirming import."
                    );
                }
            } else {
                result.getWarnings().add(
                        "Text was extracted via OCR without confidence metrics. Please verify every record manually before importing."
                );
            }

            return result;
        } catch (TesseractException | UnsatisfiedLinkError | NoClassDefFoundError ex) {
            log.error("Tesseract OCR execution failed", ex);
            throw new FileProcessingException(
                    "OCR processing failed because Tesseract native engine is not available or could not process this image. " +
                    "Verify Tesseract OCR installation and TESSDATA_PREFIX configuration, or upload an Excel/CSV/text-based PDF file."
            );
        }
    }

    public boolean isOcrAvailable() {
        try {
            String lang = appProperties.getOcr().getLanguage();
            if (lang == null || lang.isBlank()) {
                lang = "eng";
            }
            resolveTessdataDirectory(lang.trim());
            return true;
        } catch (FileProcessingException ex) {
            return false;
        }
    }

    private Path resolveTessdataDirectory(String language) {
        String trainedFile = language + ".traineddata";
        List<String> candidates = new ArrayList<>();

        if (appProperties.getOcr().getTessdataPath() != null && !appProperties.getOcr().getTessdataPath().isBlank()) {
            candidates.add(appProperties.getOcr().getTessdataPath().trim());
        }
        String envTessdata = System.getenv("TESSDATA_PREFIX");
        if (envTessdata != null && !envTessdata.isBlank()) {
            candidates.add(envTessdata.trim());
        }
        candidates.addAll(COMMON_TESSDATA_DIRS);

        for (String candidate : candidates) {
            Path p = Paths.get(candidate);
            if (Files.isDirectory(p) && Files.exists(p.resolve(trainedFile))) {
                return p;
            }
            Path nested = p.resolve("tessdata");
            if (Files.isDirectory(nested) && Files.exists(nested.resolve(trainedFile))) {
                return nested;
            }
        }

        throw new FileProcessingException(
                "Tesseract OCR language data (" + trainedFile + ") was not found on this server. " +
                "Please install Tesseract OCR and set the TESSDATA_PREFIX environment variable to your tessdata folder, " +
                "or upload the seating arrangement as Excel (.xlsx/.xls), CSV (.csv), or text-based PDF (.pdf)."
        );
    }
}
