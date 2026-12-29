package com.college.exam.service;

import com.college.exam.dto.PagedResponse;
import com.college.exam.dto.UploadHistoryDto;
import com.college.exam.exception.ResourceNotFoundException;
import com.college.exam.model.UploadHistory;
import com.college.exam.repository.UploadHistoryRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UploadHistoryService {

    private final UploadHistoryRepository uploadHistoryRepository;
    private final PrivatePdfStorageService pdfStorageService;

    public UploadHistoryService(UploadHistoryRepository uploadHistoryRepository,
                                PrivatePdfStorageService pdfStorageService) {
        this.uploadHistoryRepository = uploadHistoryRepository;
        this.pdfStorageService = pdfStorageService;
    }

    public PagedResponse<UploadHistoryDto> getHistory(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Page<UploadHistory> result = uploadHistoryRepository
                .findByDeletedFalseOrderByUploadTimestampDesc(PageRequest.of(safePage, safeSize));
        List<UploadHistoryDto> content = result.getContent().stream().map(this::toDto).toList();
        return new PagedResponse<>(content, safePage, safeSize, result.getTotalElements(), result.getTotalPages());
    }

    public UploadHistoryDto getById(String uploadId) {
        UploadHistory history = uploadHistoryRepository.findById(uploadId)
                .orElseThrow(() -> new ResourceNotFoundException("History entry not found."));
        return toDto(history);
    }

    public List<UploadHistoryDto> getRecentUploads() {
        return uploadHistoryRepository.findTop5ByOrderByUploadTimestampDesc()
                .stream()
                .filter(h -> !h.isDeleted())
                .map(this::toDto)
                .toList();
    }

    public UploadHistoryDto toDto(UploadHistory h) {
        UploadHistoryDto dto = new UploadHistoryDto();
        dto.setId(h.getId());
        dto.setOriginalFileName(h.getOriginalFileName());
        dto.setFileType(h.getFileType());
        dto.setFileSizeBytes(h.getFileSizeBytes());
        dto.setPageCount(h.getPageCount());
        dto.setExtractionStatus(h.getExtractionStatus());
        dto.setHasStoredFile(pdfStorageService.existsPdf(h.getStoredFileName()));
        dto.setUploadedBy(h.getUploadedBy());
        dto.setUploadTimestamp(h.getUploadTimestamp());
        dto.setTotalExtractedRecords(h.getTotalExtractedRecords());
        dto.setValidRecords(h.getValidRecords());
        dto.setInvalidRecords(h.getInvalidRecords());
        dto.setSuccessfulRecords(h.getSuccessfulRecords());
        dto.setUpdatedRecords(h.getUpdatedRecords());
        dto.setSkippedRecords(h.getSkippedRecords());
        dto.setFailedRecords(h.getFailedRecords());
        dto.setDuplicateRecords(h.getDuplicateRecords());
        dto.setStatus(h.getStatus() != null ? h.getStatus().name() : null);
        dto.setDeleted(h.isDeleted());
        dto.setNotes(h.getNotes());
        dto.setErrors(h.getErrors());
        dto.setAuditLogs(h.getAuditLogs());
        return dto;
    }
}
