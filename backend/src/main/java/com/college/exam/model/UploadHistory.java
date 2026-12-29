package com.college.exam.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Document(collection = "upload_history")
public class UploadHistory {

    public enum Status {
        UPLOADED,
        PROCESSING,
        COMPLETED,
        COMPLETED_WITH_ERRORS,
        PARTIAL,
        FAILED,
        CANCELLED,
        DELETED
    }

    @Id
    private String id;

    private String originalFileName;

    /**
     * Private internal UUID-based filename inside app.upload.storage-dir/pdfs.
     * NEVER expose filesystem paths or public URLs to clients.
     */
    private String storedFileName;

    private String fileType;

    private long fileSizeBytes;

    private int pageCount;

    private String extractionStatus;

    private String uploadedBy;

    @Indexed(name = "idx_upload_timestamp")
    private Instant uploadTimestamp;

    private int totalExtractedRecords;

    private int validRecords;

    private int invalidRecords;

    private int successfulRecords;

    private int updatedRecords;

    private int skippedRecords;

    private int failedRecords;

    private int duplicateRecords;

    private Status status;

    private boolean deleted;

    private String notes;

    private List<String> errors = new ArrayList<>();

    private List<String> auditLogs = new ArrayList<>();

    public UploadHistory() {
    }

    public void addAuditLog(String action, String actor, String details) {
        if (this.auditLogs == null) {
            this.auditLogs = new ArrayList<>();
        }
        String entry = Instant.now() + " | " + action + " | " + (actor != null ? actor : "system") + " | " + details;
        this.auditLogs.add(entry);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getOriginalFileName() {
        return originalFileName;
    }

    public void setOriginalFileName(String originalFileName) {
        this.originalFileName = originalFileName;
    }

    public String getStoredFileName() {
        return storedFileName;
    }

    public void setStoredFileName(String storedFileName) {
        this.storedFileName = storedFileName;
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

    public int getPageCount() {
        return pageCount;
    }

    public void setPageCount(int pageCount) {
        this.pageCount = pageCount;
    }

    public String getExtractionStatus() {
        return extractionStatus;
    }

    public void setExtractionStatus(String extractionStatus) {
        this.extractionStatus = extractionStatus;
    }

    public String getUploadedBy() {
        return uploadedBy;
    }

    public void setUploadedBy(String uploadedBy) {
        this.uploadedBy = uploadedBy;
    }

    public Instant getUploadTimestamp() {
        return uploadTimestamp;
    }

    public void setUploadTimestamp(Instant uploadTimestamp) {
        this.uploadTimestamp = uploadTimestamp;
    }

    public int getTotalExtractedRecords() {
        return totalExtractedRecords;
    }

    public void setTotalExtractedRecords(int totalExtractedRecords) {
        this.totalExtractedRecords = totalExtractedRecords;
    }

    public int getValidRecords() {
        return validRecords;
    }

    public void setValidRecords(int validRecords) {
        this.validRecords = validRecords;
    }

    public int getInvalidRecords() {
        return invalidRecords;
    }

    public void setInvalidRecords(int invalidRecords) {
        this.invalidRecords = invalidRecords;
    }

    public int getSuccessfulRecords() {
        return successfulRecords;
    }

    public void setSuccessfulRecords(int successfulRecords) {
        this.successfulRecords = successfulRecords;
    }

    public int getUpdatedRecords() {
        return updatedRecords;
    }

    public void setUpdatedRecords(int updatedRecords) {
        this.updatedRecords = updatedRecords;
    }

    public int getSkippedRecords() {
        return skippedRecords;
    }

    public void setSkippedRecords(int skippedRecords) {
        this.skippedRecords = skippedRecords;
    }

    public int getFailedRecords() {
        return failedRecords;
    }

    public void setFailedRecords(int failedRecords) {
        this.failedRecords = failedRecords;
    }

    public int getDuplicateRecords() {
        return duplicateRecords;
    }

    public void setDuplicateRecords(int duplicateRecords) {
        this.duplicateRecords = duplicateRecords;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public List<String> getErrors() {
        return errors;
    }

    public void setErrors(List<String> errors) {
        this.errors = errors != null ? errors : new ArrayList<>();
    }

    public List<String> getAuditLogs() {
        return auditLogs;
    }

    public void setAuditLogs(List<String> auditLogs) {
        this.auditLogs = auditLogs != null ? auditLogs : new ArrayList<>();
    }
}
