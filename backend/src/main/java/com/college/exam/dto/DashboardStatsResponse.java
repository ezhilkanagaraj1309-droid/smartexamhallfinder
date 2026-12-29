package com.college.exam.dto;

import java.util.List;
import java.util.Map;

public class DashboardStatsResponse {
    private long totalRecords;
    private long totalUniqueStudents;
    private long totalExaminations;
    private long totalSuccessfulUploads;
    private long totalUploadedFiles;
    private long totalImportedRecords;
    private long totalFailedRecords;
    private long totalHalls;
    private long totalBlocks;
    private List<Map<String, Object>> recordsByHall;
    private List<Map<String, Object>> recordsByBlock;
    private List<Map<String, Object>> recordsByExam;
    private List<UploadHistoryDto> recentUploads;

    public long getTotalRecords() {
        return totalRecords;
    }

    public void setTotalRecords(long totalRecords) {
        this.totalRecords = totalRecords;
    }

    public long getTotalUniqueStudents() {
        return totalUniqueStudents;
    }

    public void setTotalUniqueStudents(long totalUniqueStudents) {
        this.totalUniqueStudents = totalUniqueStudents;
    }

    public long getTotalExaminations() {
        return totalExaminations;
    }

    public void setTotalExaminations(long totalExaminations) {
        this.totalExaminations = totalExaminations;
    }

    public long getTotalSuccessfulUploads() {
        return totalSuccessfulUploads;
    }

    public void setTotalSuccessfulUploads(long totalSuccessfulUploads) {
        this.totalSuccessfulUploads = totalSuccessfulUploads;
    }

    public long getTotalUploadedFiles() {
        return totalUploadedFiles;
    }

    public void setTotalUploadedFiles(long totalUploadedFiles) {
        this.totalUploadedFiles = totalUploadedFiles;
    }

    public long getTotalImportedRecords() {
        return totalImportedRecords;
    }

    public void setTotalImportedRecords(long totalImportedRecords) {
        this.totalImportedRecords = totalImportedRecords;
    }

    public long getTotalFailedRecords() {
        return totalFailedRecords;
    }

    public void setTotalFailedRecords(long totalFailedRecords) {
        this.totalFailedRecords = totalFailedRecords;
    }

    public long getTotalHalls() {
        return totalHalls;
    }

    public void setTotalHalls(long totalHalls) {
        this.totalHalls = totalHalls;
    }

    public long getTotalBlocks() {
        return totalBlocks;
    }

    public void setTotalBlocks(long totalBlocks) {
        this.totalBlocks = totalBlocks;
    }

    public List<Map<String, Object>> getRecordsByHall() {
        return recordsByHall;
    }

    public void setRecordsByHall(List<Map<String, Object>> recordsByHall) {
        this.recordsByHall = recordsByHall;
    }

    public List<Map<String, Object>> getRecordsByBlock() {
        return recordsByBlock;
    }

    public void setRecordsByBlock(List<Map<String, Object>> recordsByBlock) {
        this.recordsByBlock = recordsByBlock;
    }

    public List<Map<String, Object>> getRecordsByExam() {
        return recordsByExam;
    }

    public void setRecordsByExam(List<Map<String, Object>> recordsByExam) {
        this.recordsByExam = recordsByExam;
    }

    public List<UploadHistoryDto> getRecentUploads() {
        return recentUploads;
    }

    public void setRecentUploads(List<UploadHistoryDto> recentUploads) {
        this.recentUploads = recentUploads;
    }
}
