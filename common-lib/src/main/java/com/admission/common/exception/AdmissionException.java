package com.admission.common.exception;

import org.springframework.http.HttpStatus;

public class AdmissionException extends RuntimeException {

    private final HttpStatus status;
    private final String title;

    public AdmissionException(HttpStatus status, String title, String message) {
        super(message);
        this.status = status;
        this.title = title;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getTitle() {
        return title;
    }
}
