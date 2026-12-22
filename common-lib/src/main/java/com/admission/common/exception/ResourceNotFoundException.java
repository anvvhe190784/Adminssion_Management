package com.admission.common.exception;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends AdmissionException {
    public ResourceNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "Resource Not Found", message);
    }
}
