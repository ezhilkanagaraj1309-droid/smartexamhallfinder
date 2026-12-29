package com.college.exam.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public class UploadConfirmRequest {

    private String previewToken;

    @Size(max = 255)
    private String originalFileName;

    @Size(max = 30)
    private String fileType;

    private long fileSizeBytes;

    private String defaultDuplicateStrategy = "SKIP";

    @NotEmpty(message = "There are no rows to import.")
    private List<UploadPreviewRowDto> rows;

    public String getPreviewToken() {
        return previewToken;
    }

    public void setPreviewToken(String previewToken) {
        this.previewToken = previewToken;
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

    public String getDefaultDuplicateStrategy() {
        return defaultDuplicateStrategy;
    }

    public void setDefaultDuplicateStrategy(String defaultDuplicateStrategy) {
        this.defaultDuplicateStrategy = defaultDuplicateStrategy;
    }

    public List<UploadPreviewRowDto> getRows() {
        return rows;
    }

    public void setRows(List<UploadPreviewRowDto> rows) {
        this.rows = rows;
    }
}
