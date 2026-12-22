package com.admission.common.exception;

import com.admission.common.constants.HeaderConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void handleAdmissionException_shouldReturnRfc7807WithCorrelationId() {
        MDC.put(HeaderConstants.MDC_CORRELATION_ID, "corr-abc-123");

        ProblemDetail result = handler.handleAdmissionException(new ResourceNotFoundException("Application not found"));

        assertThat(result.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
        assertThat(result.getTitle()).isEqualTo("Resource Not Found");
        assertThat(result.getDetail()).isEqualTo("Application not found");
        assertThat(result.getProperties()).containsEntry("correlationId", "corr-abc-123");
        assertThat(result.getProperties()).containsKey("timestamp");
    }

    @Test
    void handleUnexpected_shouldSuppressInternalErrorDetails() {
        ProblemDetail result = handler.handleUnexpected(new RuntimeException("SQL password leak simulation"));

        assertThat(result.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
        assertThat(result.getDetail()).isEqualTo("An unexpected error occurred");
        assertThat(result.getDetail()).doesNotContain("SQL password");
    }
}
