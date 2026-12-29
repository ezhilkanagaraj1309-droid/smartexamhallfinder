package com.college.exam.dto;

import java.util.List;
import java.util.Map;

public class UploadPreviewResponse {
    private String previewToken;
    private String uploadId;
    private String originalFileName;
    private String fileType;
    private long fileSizeBytes;
    private int pageCount;
    private List<String> availableSheets;
    private String selectedSheet;
    private List<String> detectedHeaders;
    private Map<String, Integer> columnMapping;
    private boolean mappingUncertain;
    private List<String> missingCoreFields;
    private List<UploadPreviewRowDto> rows;
    private int totalRows;
    private int validRows;
    private int warningRows;
    private int invalidRows;
    private int duplicateRows;
    private boolean ocrUsed;
    private Double averageOcrConfidence;
    private String rawExtractedText;
    private List<String> warnings;

    public String getPreviewToken() {
        return previewToken;
    }

    public void setPreviewToken(String previewToken) {
        this.previewToken = previewToken;
    }

    public String getUploadId() {
        return uploadId;
    }

    public void setUploadId(String uploadId) {
        this.uploadId = uploadId;
    }

    public int getPageCount() {
        return pageCount;
    }

    public void setPageCount(int pageCount) {
        this.pageCount = pageCount;
    }

    public String getOriginalFileName() {
        return originalFileName;
    }

    public void setOriginalFileName(String originalFileName) {
        this.originalFileName = originalFileName;
    }

    public String getFileType() {
        return fileType;
    }

    public void setFileType(String fileType) {
        this.fileType = fileType;
    }

    public long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public void setFileSizeBytes(long fileSizeBytes) {
        this.fileSizeBytes = fileSizeBytes;
    }

    public List<String> getAvailableSheets() {
        return availableSheets;
    }

    public void setAvailableSheets(List<String> availableSheets) {
        this.availableSheets = availableSheets;
    }

    public String getSelectedSheet() {
        return selectedSheet;
    }

    public void setSelectedSheet(String selectedSheet) {
        this.selectedSheet = selectedSheet;
    }

    public List<String> getDetectedHeaders() {
        return detectedHeaders;
    }

    public void setDetectedHeaders(List<String> detectedHeaders) {
        this.detectedHeaders = detectedHeaders;
    }

    public Map<String, Integer> getColumnMapping() {
        return columnMapping;
    }

    public void setColumnMapping(Map<String, Integer> columnMapping) {
        this.columnMapping = columnMapping;
    }

    public boolean isMappingUncertain() {
        return mappingUncertain;
    }

    public void setMappingUncertain(boolean mappingUncertain) {
        this.mappingUncertain = mappingUncertain;
    }

    public List<String> getMissingCoreFields() {
        return missingCoreFields;
    }

    public void setMissingCoreFields(List<String> missingCoreFields) {
        this.missingCoreFields = missingCoreFields;
    }

    public List<UploadPreviewRowDto> getRows() {
        return rows;
    }

    public void setRows(List<UploadPreviewRowDto> rows) {
        this.rows = rows;
    }

    public int getTotalRows() {
        return totalRows;
    }

    public void setTotalRows(int totalRows) {
        this.totalRows = totalRows;
    }

    public int getValidRows() {
        return validRows;
    }

    public void setValidRows(int validRows) {
        this.validRows = validRows;
    }

    public int getWarningRows() {
        return warningRows;
    }

    public void setWarningRows(int warningRows) {
        this.warningRows = warningRows;
    }

    public int getInvalidRows() {
        return invalidRows;
    }

    public void setInvalidRows(int invalidRows) {
        this.invalidRows = invalidRows;
    }

    public int getDuplicateRows() {
        return duplicateRows;
    }

    public void setDuplicateRows(int duplicateRows) {
        this.duplicateRows = duplicateRows;
    }

    public boolean isOcrUsed() {
        return ocrUsed;
    }

    public void setOcrUsed(boolean ocrUsed) {
        this.ocrUsed = ocrUsed;
    }

    public Double getAverageOcrConfidence() {
        return averageOcrConfidence;
    }

    public void setAverageOcrConfidence(Double averageOcrConfidence) {
        this.averageOcrConfidence = averageOcrConfidence;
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
        this.warnings = warnings;
    }
}
