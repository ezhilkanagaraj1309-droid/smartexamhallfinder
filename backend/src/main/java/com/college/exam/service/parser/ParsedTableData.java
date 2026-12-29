package com.college.exam.service.parser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ParsedTableData {
    private List<String> availableSheets = new ArrayList<>();
    private String selectedSheet;
    private List<String> headers = new ArrayList<>();
    private List<List<String>> rows = new ArrayList<>();
    private Map<String, String> contextualMetadata = new LinkedHashMap<>();
    private boolean ocrUsed;
    private int pageCount;
    private Double averageOcrConfidence;
    private List<Double> rowConfidences = new ArrayList<>();
    private String rawExtractedText;
    private List<String> warnings = new ArrayList<>();

    public List<String> getAvailableSheets() {
        return availableSheets;
    }

    public void setAvailableSheets(List<String> availableSheets) {
        this.availableSheets = availableSheets != null ? availableSheets : new ArrayList<>();
    }

    public String getSelectedSheet() {
        return selectedSheet;
    }

    public void setSelectedSheet(String selectedSheet) {
        this.selectedSheet = selectedSheet;
    }

    public List<String> getHeaders() {
        return headers;
    }

    public void setHeaders(List<String> headers) {
        this.headers = headers != null ? headers : new ArrayList<>();
    }

    public List<List<String>> getRows() {
        return rows;
    }

    public void setRows(List<List<String>> rows) {
        this.rows = rows != null ? rows : new ArrayList<>();
    }

    public Map<String, String> getContextualMetadata() {
        return contextualMetadata;
    }

    public void setContextualMetadata(Map<String, String> contextualMetadata) {
        this.contextualMetadata = contextualMetadata != null ? contextualMetadata : new LinkedHashMap<>();
    }

    public boolean isOcrUsed() {
        return ocrUsed;
    }

    public void setOcrUsed(boolean ocrUsed) {
        this.ocrUsed = ocrUsed;
    }

    public int getPageCount() {
        return pageCount;
    }

    public void setPageCount(int pageCount) {
        this.pageCount = pageCount;
    }

    public Double getAverageOcrConfidence() {
        return averageOcrConfidence;
    }

    public void setAverageOcrConfidence(Double averageOcrConfidence) {
        this.averageOcrConfidence = averageOcrConfidence;
    }

    public List<Double> getRowConfidences() {
        return rowConfidences;
    }

    public void setRowConfidences(List<Double> rowConfidences) {
        this.rowConfidences = rowConfidences != null ? rowConfidences : new ArrayList<>();
    }

    public String getRawExtractedText() {
        return rawExtractedText;
    }

    public void setRawExtractedText(String rawExtractedText) {
        this.rawExtractedText = rawExtractedText;
    }

    public List<String> getWarnings() {
        return warnings;
    }

    public void setWarnings(List<String> warnings) {
        this.warnings = warnings != null ? warnings : new ArrayList<>();
    }
}
