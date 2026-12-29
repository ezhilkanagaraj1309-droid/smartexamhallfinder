package com.college.exam.dto;

import java.time.Instant;
import java.util.List;

public class ApiErrorResponse {
    private Instant timestamp;
    private int status;
    private String code;
    private String message;
    private List<String> details;

    public ApiErrorResponse() {
    }

    public ApiErrorResponse(Instant timestamp, int status, String code, String message, List<String> details) {
        this.timestamp = timestamp;
        this.status = status;
        this.code = code;
        this.message = message;
        this.details = details;
    }

    public static ApiErrorResponse of(int status, String code, String message) {
        return new ApiErrorResponse(Instant.now(), status, code, message, null);
    }

    public static ApiErrorResponse of(int status, String code, String message, List<String> details) {
        return new ApiErrorResponse(Instant.now(), status, code, message, details);
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public int getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public List<String> getDetails() {
        return details;
    }
}
