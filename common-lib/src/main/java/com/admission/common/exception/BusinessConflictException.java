package com.admission.common.exception;

import org.springframework.http.HttpStatus;

public class BusinessConflictException extends AdmissionException {
    public BusinessConflictException(String message) {
        super(HttpStatus.CONFLICT, "Business Conflict", message);
    }
}
