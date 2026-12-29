package com.college.exam.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Admin admin = new Admin();
    private Upload upload = new Upload();
    private Ocr ocr = new Ocr();
    private RateLimit rateLimit = new RateLimit();
    private String frontendDir = "../frontend";
    private String collegeName = "Smart Exam Seat Finder";

    public static class Admin {
        private String email = "admin@college.in";
        private String initialPassword = "";

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getInitialPassword() {
            return initialPassword;
        }

        public void setInitialPassword(String initialPassword) {
            this.initialPassword = initialPassword;
        }
    }

    public static class Upload {
        private long maxFileSizeBytes = 50L * 1024L * 1024L;
        private int previewTtlMinutes = 120;
        private int maxRowsPerFile = 10000;
        private String storageDir = "./data/uploads";
        private boolean pdfOnly = true;

        public long getMaxFileSizeBytes() {
            return maxFileSizeBytes;
        }

        public void setMaxFileSizeBytes(long maxFileSizeBytes) {
            this.maxFileSizeBytes = maxFileSizeBytes;
        }

        public int getPreviewTtlMinutes() {
            return previewTtlMinutes;
        }

        public void setPreviewTtlMinutes(int previewTtlMinutes) {
            this.previewTtlMinutes = previewTtlMinutes;
        }

        public int getMaxRowsPerFile() {
            return maxRowsPerFile;
        }

        public void setMaxRowsPerFile(int maxRowsPerFile) {
            this.maxRowsPerFile = maxRowsPerFile;
        }

        public String getStorageDir() {
            return storageDir;
        }

        public void setStorageDir(String storageDir) {
            this.storageDir = storageDir;
        }

        public boolean isPdfOnly() {
            return pdfOnly;
        }

        public void setPdfOnly(boolean pdfOnly) {
            this.pdfOnly = pdfOnly;
        }
    }

    public static class Ocr {
        private String tessdataPath = "";
        private String language = "eng";
        private double minConfidence = 60.0;

        public String getTessdataPath() {
            return tessdataPath;
        }

        public void setTessdataPath(String tessdataPath) {
            this.tessdataPath = tessdataPath;
        }

        public String getLanguage() {
            return language;
        }

        public void setLanguage(String language) {
            this.language = language;
        }

        public double getMinConfidence() {
            return minConfidence;
        }

        public void setMinConfidence(double minConfidence) {
            this.minConfidence = minConfidence;
        }
    }

    public static class RateLimit {
        private int studentPerMinute = 60;
        private int loginPerMinute = 10;

        public int getStudentPerMinute() {
            return studentPerMinute;
        }

        public void setStudentPerMinute(int studentPerMinute) {
            this.studentPerMinute = studentPerMinute;
        }

        public int getLoginPerMinute() {
            return loginPerMinute;
        }

        public void setLoginPerMinute(int loginPerMinute) {
            this.loginPerMinute = loginPerMinute;
        }
    }

    public Admin getAdmin() {
        return admin;
    }

    public void setAdmin(Admin admin) {
        this.admin = admin;
    }

    public Upload getUpload() {
        return upload;
    }

    public void setUpload(Upload upload) {
        this.upload = upload;
    }

    public Ocr getOcr() {
        return ocr;
    }

    public void setOcr(Ocr ocr) {
        this.ocr = ocr;
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    public void setRateLimit(RateLimit rateLimit) {
        this.rateLimit = rateLimit;
    }

    public String getFrontendDir() {
        return frontendDir;
    }

    public void setFrontendDir(String frontendDir) {
        this.frontendDir = frontendDir;
    }

    public String getCollegeName() {
        return collegeName;
    }

    public void setCollegeName(String collegeName) {
        this.collegeName = collegeName;
    }
}
