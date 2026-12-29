package com.college.exam.service;

import com.college.exam.config.AppProperties;
import com.college.exam.dto.UploadPreviewResponse;
import com.college.exam.exception.FileProcessingException;
import com.college.exam.exception.ResourceNotFoundException;
import com.college.exam.repository.UploadHistoryRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

/**
 * Securely stores uploaded PDF documents and persisted extraction previews
 * strictly OUTSIDE any public static frontend directory.
 */
@Service
public class PrivatePdfStorageService {

    private static final Logger log = LoggerFactory.getLogger(PrivatePdfStorageService.class);

    private final Path pdfDir;
    private final Path batchDir;
    private final ObjectMapper objectMapper;
    private final UploadHistoryRepository uploadHistoryRepository;

    public PrivatePdfStorageService(AppProperties appProperties,
                                    ObjectMapper objectMapper,
                                    UploadHistoryRepository uploadHistoryRepository) {
        this.objectMapper = objectMapper;
        this.uploadHistoryRepository = uploadHistoryRepository;
        Path root = Paths.get(appProperties.getUpload().getStorageDir()).toAbsolutePath().normalize();
        this.pdfDir = root.resolve("pdfs").normalize();
        this.batchDir = root.resolve("batches").normalize();
        try {
            Files.createDirectories(this.pdfDir);
            Files.createDirectories(this.batchDir);
        } catch (IOException ex) {
            log.warn("Unable to initialize private upload storage directories under {}", root, ex);
        }
    }

    public String savePdf(byte[] pdfBytes) {
        if (pdfBytes == null || pdfBytes.length == 0) {
            throw new FileProcessingException("Cannot store an empty PDF file.");
        }
        String internalName = UUID.randomUUID() + ".pdf";
        Path target = resolveSafe(pdfDir, internalName);
        try {
            Files.createDirectories(pdfDir);
            Files.write(target, pdfBytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            return internalName;
        } catch (IOException ex) {
            log.error("Failed to save uploaded PDF to private storage", ex);
            throw new FileProcessingException("Unable to store uploaded PDF file safely on the server.");
        }
    }

    public byte[] readPdf(String storedFileName) {
        Path target = resolveSafe(pdfDir, storedFileName);
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new ResourceNotFoundException("The original PDF file is no longer available in private storage.");
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            log.error("Failed to read PDF from private storage", ex);
            throw new FileProcessingException("Unable to read stored PDF file.");
        }
    }

    public boolean existsPdf(String storedFileName) {
        if (storedFileName == null || storedFileName.isBlank()) {
            return false;
        }
        try {
            Path target = resolveSafe(pdfDir, storedFileName);
            return Files.exists(target) && Files.isRegularFile(target);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public void deletePdfIfUnreferenced(String storedFileName, String excludingHistoryId) {
        if (storedFileName == null || storedFileName.isBlank()) {
            return;
        }
        long refs = uploadHistoryRepository.countByStoredFileName(storedFileName);
        // Only remove if no other history entry references this stored file
        if (refs > (excludingHistoryId != null ? 1 : 0)) {
            log.info("Retaining stored PDF '{}' because {} history record(s) still reference it.", storedFileName, refs);
            return;
        }
        try {
            Path target = resolveSafe(pdfDir, storedFileName);
            Files.deleteIfExists(target);
        } catch (Exception ex) {
            log.warn("Unable to delete stored PDF file '{}': {}", storedFileName, ex.getMessage());
        }
    }

    public void savePendingBatch(String batchId, UploadPreviewResponse preview) {
        String safeName = sanitizeId(batchId) + ".json";
        Path target = resolveSafe(batchDir, safeName);
        try {
            Files.createDirectories(batchDir);
            byte[] json = objectMapper.writeValueAsBytes(preview);
            Files.write(target, json, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        } catch (IOException ex) {
            log.warn("Unable to persist pending extraction batch '{}': {}", batchId, ex.getMessage());
        }
    }

    public UploadPreviewResponse loadPendingBatch(String batchId) {
        String safeName = sanitizeId(batchId) + ".json";
        Path target = resolveSafe(batchDir, safeName);
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            return null;
        }
        try {
            return objectMapper.readValue(Files.readAllBytes(target), UploadPreviewResponse.class);
        } catch (IOException ex) {
            log.warn("Unable to load pending extraction batch '{}': {}", batchId, ex.getMessage());
            return null;
        }
    }

    public void deletePendingBatch(String batchId) {
        if (batchId == null || batchId.isBlank()) {
            return;
        }
        try {
            String safeName = sanitizeId(batchId) + ".json";
            Path target = resolveSafe(batchDir, safeName);
            Files.deleteIfExists(target);
        } catch (Exception ex) {
            log.warn("Unable to remove pending batch file '{}': {}", batchId, ex.getMessage());
        }
    }

    private String sanitizeId(String id) {
        if (id == null || id.isBlank() || !id.matches("^[A-Za-z0-9\\-_]{4,80}$")) {
            throw new FileProcessingException("Invalid upload batch identifier.");
        }
        return id;
    }

    private Path resolveSafe(Path baseDir, String fileName) {
        if (fileName == null || fileName.isBlank() || fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
            throw new FileProcessingException("Invalid internal file reference.");
        }
        Path resolved = baseDir.resolve(fileName).normalize();
        if (!resolved.startsWith(baseDir)) {
            throw new FileProcessingException("Access outside private storage directory is forbidden.");
        }
        return resolved;
    }
}
