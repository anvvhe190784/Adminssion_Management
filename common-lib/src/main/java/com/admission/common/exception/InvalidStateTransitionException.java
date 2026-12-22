package com.admission.common.exception;

import org.springframework.http.HttpStatus;

public class InvalidStateTransitionException extends AdmissionException {
    public InvalidStateTransitionException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "Invalid State Transition", message);
    }
}
