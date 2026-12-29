package com.college.exam.util;

import com.college.exam.exception.FileProcessingException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class FileValidationUtil {

    public enum SupportedFileType {
        XLSX("xlsx"),
        XLS("xls"),
        CSV("csv"),
        PDF("pdf"),
        IMAGE("image");

        private final String label;

        SupportedFileType(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "xlsx", "xls", "csv", "pdf", "jpg", "jpeg", "png"
    );

    private static final Map<String, Set<String>> ALLOWED_MIME_TYPES = Map.of(
            "xlsx", Set.of(
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/octet-stream",
                    "application/zip"
            ),
            "xls", Set.of(
                    "application/vnd.ms-excel",
                    "application/octet-stream",
                    "application/x-msexcel"
            ),
            "csv", Set.of(
                    "text/csv",
                    "application/csv",
                    "text/plain",
                    "application/vnd.ms-excel",
                    "application/octet-stream"
            ),
            "pdf", Set.of(
                    "application/pdf",
                    "application/octet-stream"
            ),
            "jpg", Set.of("image/jpeg", "image/pjpeg", "application/octet-stream"),
            "jpeg", Set.of("image/jpeg", "image/pjpeg", "application/octet-stream"),
            "png", Set.of("image/png", "application/octet-stream")
    );

    private FileValidationUtil() {
    }

    public static String sanitizeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "uploaded_file";
        }
        String base = Paths.get(originalFilename.replace('\\', '/')).getFileName().toString();
        return base.replaceAll("[^A-Za-z0-9._\\- ()]", "_");
    }

    public static String getExtension(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * Strict PDF-only validator used by the Admin Portal upload module.
     * Rejects Excel, CSV, Word, JPG, PNG, empty, oversized, and non-PDF signature files.
     */
    public static SupportedFileType validatePdfOnly(MultipartFile file, long maxFileSizeBytes) {
        if (file == null || file.isEmpty()) {
            throw new FileProcessingException("Uploaded PDF file is empty. Please choose a valid PDF document.");
        }
        if (file.getSize() > maxFileSizeBytes) {
            long maxMb = Math.max(1, maxFileSizeBytes / (1024 * 1024));
            throw new FileProcessingException("PDF file size exceeds the maximum allowed limit of " + maxMb + " MB.");
        }

        String safeName = sanitizeFilename(file.getOriginalFilename());
        String ext = getExtension(safeName);
        if (!"pdf".equals(ext)) {
            throw new FileProcessingException(
                    "Unsupported file type '." + ext + "'. Only PDF (.pdf) files are accepted. " +
                    "Scanned images embedded inside a PDF are processed automatically with OCR."
            );
        }

        String contentType = file.getContentType();
        if (contentType != null && !contentType.isBlank()) {
            String baseMime = contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
            if (!ALLOWED_MIME_TYPES.get("pdf").contains(baseMime)) {
                throw new FileProcessingException("Invalid MIME type '" + baseMime + "'. Only valid PDF documents are accepted.");
            }
        }

        verifyMagicBytes(file, "pdf");
        return SupportedFileType.PDF;
    }

    /**
     * Strictly validates uploaded file presence, size, extension, MIME type, and magic bytes.
     */
    public static SupportedFileType validate(MultipartFile file, long maxFileSizeBytes) {
        if (file == null || file.isEmpty()) {
            throw new FileProcessingException("Uploaded file is empty. Please choose a valid seating file.");
        }
        if (file.getSize() > maxFileSizeBytes) {
            long maxMb = Math.max(1, maxFileSizeBytes / (1024 * 1024));
            throw new FileProcessingException("File size exceeds the maximum allowed limit of " + maxMb + " MB.");
        }

        String safeName = sanitizeFilename(file.getOriginalFilename());
        String ext = getExtension(safeName);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new FileProcessingException(
                    "Unsupported file type '." + ext + "'. Allowed formats: .xlsx, .xls, .csv, .pdf, .jpg, .jpeg, .png."
            );
        }

        String contentType = file.getContentType();
        if (contentType != null && !contentType.isBlank()) {
            String baseMime = contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
            Set<String> allowedMimes = ALLOWED_MIME_TYPES.get(ext);
            if (allowedMimes != null && !allowedMimes.contains(baseMime)) {
                throw new FileProcessingException(
                        "Invalid MIME type '" + baseMime + "' for file extension '." + ext + "'."
                );
            }
        }

        verifyMagicBytes(file, ext);

        return switch (ext) {
            case "xlsx" -> SupportedFileType.XLSX;
            case "xls" -> SupportedFileType.XLS;
            case "csv" -> SupportedFileType.CSV;
            case "pdf" -> SupportedFileType.PDF;
            case "jpg", "jpeg", "png" -> SupportedFileType.IMAGE;
            default -> throw new FileProcessingException("Unsupported file type.");
        };
    }

    private static void verifyMagicBytes(MultipartFile file, String ext) {
        byte[] header = new byte[8];
        int read;
        try (InputStream is = file.getInputStream()) {
            read = is.read(header);
        } catch (IOException ex) {
            throw new FileProcessingException("Unable to read uploaded file content.");
        }
        if (read <= 0) {
            throw new FileProcessingException("Uploaded file contains no readable data.");
        }

        switch (ext) {
            case "xlsx" -> {
                // ZIP signature: PK\x03\x04
                if (read < 4 || header[0] != 0x50 || header[1] != 0x4B) {
                    throw new FileProcessingException("Invalid .xlsx file signature. The file may be corrupted or renamed.");
                }
            }
            case "xls" -> {
                // OLE2 Compound File signature: D0 CF 11 E0 A1 B1 1A E1
                if (read < 4 || (header[0] & 0xFF) != 0xD0 || (header[1] & 0xFF) != 0xCF
                        || (header[2] & 0xFF) != 0x11 || (header[3] & 0xFF) != 0xE0) {
                    throw new FileProcessingException("Invalid .xls file signature. The file may be corrupted or renamed.");
                }
            }
            case "pdf" -> {
                // %PDF
                if (read < 4 || header[0] != '%' || header[1] != 'P' || header[2] != 'D' || header[3] != 'F') {
                    throw new FileProcessingException("Invalid .pdf file signature. The file may be corrupted or renamed.");
                }
            }
            case "png" -> {
                // 89 50 4E 47
                if (read < 4 || (header[0] & 0xFF) != 0x89 || header[1] != 0x50
                        || header[2] != 0x4E || header[3] != 0x47) {
                    throw new FileProcessingException("Invalid .png image signature.");
                }
            }
            case "jpg", "jpeg" -> {
                // FF D8 FF
                if (read < 3 || (header[0] & 0xFF) != 0xFF || (header[1] & 0xFF) != 0xD8
                        || (header[2] & 0xFF) != 0xFF) {
                    throw new FileProcessingException("Invalid JPEG image signature.");
                }
            }
            case "csv" -> {
                // Reject binary NUL bytes in CSV
                for (int i = 0; i < read; i++) {
                    if (header[i] == 0x00) {
                        throw new FileProcessingException("Invalid .csv file: binary content detected.");
                    }
                }
            }
            default -> {
            }
        }
    }
}
