package com.college.exam.exception;

import org.springframework.http.HttpStatus;

public class DuplicateRecordException extends ApiException {
    public DuplicateRecordException(String message) {
        super(HttpStatus.CONFLICT, "DUPLICATE_RECORD", message);
    }
}
