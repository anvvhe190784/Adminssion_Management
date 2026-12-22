package com.admission.common.exception;

import org.springframework.http.HttpStatus;

public class ForbiddenAccessException extends AdmissionException {
    public ForbiddenAccessException(String message) {
        super(HttpStatus.FORBIDDEN, "Access Denied", message);
    }
}
