package com.admission.common.exception;

import org.springframework.http.HttpStatus;

public class UnauthorizedException extends AdmissionException {
    public UnauthorizedException(String message) {
        super(HttpStatus.UNAUTHORIZED, "Unauthorized", message);
    }
}
