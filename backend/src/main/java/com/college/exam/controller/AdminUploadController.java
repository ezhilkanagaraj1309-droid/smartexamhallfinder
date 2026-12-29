package com.college.exam.controller;

import com.college.exam.config.AppProperties;
import com.college.exam.dto.PagedResponse;
import com.college.exam.dto.UploadConfirmRequest;
import com.college.exam.dto.UploadConfirmResponse;
import com.college.exam.dto.UploadHistoryDto;
import com.college.exam.dto.UploadPreviewResponse;
import com.college.exam.dto.UploadPreviewRowDto;
import com.college.exam.service.DocumentUploadService;
import com.college.exam.service.UploadHistoryService;
import com.college.exam.service.parser.OcrDocumentParser;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/upload")
public class AdminUploadController {

    private final DocumentUploadService documentUploadService;
    private final UploadHistoryService uploadHistoryService;
    private final OcrDocumentParser ocrDocumentParser;
    private final AppProperties appProperties;

    public AdminUploadController(DocumentUploadService documentUploadService,
                                 UploadHistoryService uploadHistoryService,
                                 OcrDocumentParser ocrDocumentParser,
                                 AppProperties appProperties) {
        this.documentUploadService = documentUploadService;
        this.uploadHistoryService = uploadHistoryService;
        this.ocrDocumentParser = ocrDocumentParser;
        this.appProperties = appProperties;
    }

    @GetMapping("/capabilities")
    public ResponseEntity<Map<String, Object>> capabilities() {
        return ResponseEntity.ok(Map.of(
                "ocrAvailable", ocrDocumentParser.isOcrAvailable(),
                "pdfOnly", appProperties.getUpload().isPdfOnly(),
                "maxUploadSizeBytes", appProperties.getUpload().getMaxFileSizeBytes(),
                "supportedExtensions", appProperties.getUpload().isPdfOnly()
                        ? new String[]{".pdf"}
                        : new String[]{".pdf", ".xlsx", ".xls", ".csv", ".jpg", ".jpeg", ".png"}
        ));
    }

    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadPreviewResponse> previewUpload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "sheetName", required = false) String sheetName,
            Authentication authentication) {
        return ResponseEntity.ok(documentUploadService.previewUpload(file, sheetName, authentication.getName()));
    }

    @PostMapping(value = "/pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<UploadPreviewResponse>> uploadMultiplePdfs(
            @RequestParam("files") MultipartFile[] files,
            Authentication authentication) {
        return ResponseEntity.ok(documentUploadService.previewMultiplePdfs(files, authentication.getName()));
    }

    @GetMapping("/pending")
    public ResponseEntity<List<UploadHistoryDto>> pendingBatches() {
        return ResponseEntity.ok(documentUploadService.getPendingBatches());
    }

    @GetMapping("/{uploadId}/preview")
    public ResponseEntity<UploadPreviewResponse> resumePreview(
            @PathVariable String uploadId,
            Authentication authentication) {
        return ResponseEntity.ok(documentUploadService.resumePreview(uploadId, authentication.getName()));
    }

    @GetMapping("/{uploadId}/pdf")
    public ResponseEntity<byte[]> downloadOriginalPdf(
            @PathVariable String uploadId,
            @RequestParam(defaultValue = "false") boolean download) {
        var resource = documentUploadService.loadOriginalPdf(uploadId);
        ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(resource.originalFileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.APPLICATION_PDF)
                .body(resource.content());
    }

    @PostMapping("/remap")
    public ResponseEntity<UploadPreviewResponse> remapPreview(
            @RequestBody RemapRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(documentUploadService.remapPreview(
                request.previewToken(),
                request.sheetName(),
                request.columnMapping(),
                authentication.getName()
        ));
    }

    @PostMapping("/revalidate")
    public ResponseEntity<UploadPreviewResponse> revalidateRows(
            @RequestBody RevalidateRequest request) {
        return ResponseEntity.ok(documentUploadService.revalidateRows(request.rows()));
    }

    @PostMapping("/confirm")
    public ResponseEntity<UploadConfirmResponse> confirmImport(
            @Valid @RequestBody UploadConfirmRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(documentUploadService.confirmImport(request, authentication.getName()));
    }

    @PostMapping("/cancel")
    public ResponseEntity<Map<String, String>> cancelPreview(
            @RequestBody CancelRequest request,
            Authentication authentication) {
        documentUploadService.cancelPreview(
                request.previewToken(),
                authentication.getName(),
                request.recordHistory()
        );
        return ResponseEntity.ok(Map.of("message", "Upload preview cancelled."));
    }

    @GetMapping("/history")
    public ResponseEntity<PagedResponse<UploadHistoryDto>> getHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(uploadHistoryService.getHistory(page, size));
    }

    @GetMapping("/{uploadId}")
    public ResponseEntity<UploadHistoryDto> getUploadDetails(@PathVariable String uploadId) {
        return ResponseEntity.ok(uploadHistoryService.getById(uploadId));
    }

    @DeleteMapping("/{uploadId}")
    public ResponseEntity<Map<String, Object>> deleteHistory(
            @PathVariable String uploadId,
            @RequestParam(defaultValue = "false") boolean deleteRecords,
            Authentication authentication) {
        return ResponseEntity.ok(documentUploadService.deleteHistory(uploadId, deleteRecords, authentication.getName()));
    }

    public record RemapRequest(
            String previewToken,
            String sheetName,
            Map<String, Integer> columnMapping
    ) {
    }

    public record CancelRequest(
            String previewToken,
            boolean recordHistory
    ) {
    }

    public record RevalidateRequest(
            List<UploadPreviewRowDto> rows
    ) {
    }
}
