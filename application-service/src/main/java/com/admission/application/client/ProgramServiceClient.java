package com.admission.application.client;

import com.admission.common.exception.AdmissionException;
import com.admission.common.exception.BusinessConflictException;
import com.admission.common.exception.ResourceNotFoundException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.UUID;

@Component
public class ProgramServiceClient {

    private static final Logger log = LoggerFactory.getLogger(ProgramServiceClient.class);

    private final RestClient restClient;

    public ProgramServiceClient(RestClient.Builder loadBalancedRestClientBuilder) {
        this.restClient = loadBalancedRestClientBuilder
                .baseUrl("http://program-service")
                .build();
    }

    @CircuitBreaker(name = "programService", fallbackMethod = "verifyProgramFallback")
    @Retry(name = "programService")
    public ProgramSummary verifyProgramOpen(UUID programId) {
        ProgramSummary program;
        try {
            program = restClient.get()
                    .uri("/api/v1/programs/{id}", programId)
                    .retrieve()
                    .body(ProgramSummary.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Program not found: " + programId);
        }

        if (program == null) {
            throw new ResourceNotFoundException("Program not found: " + programId);
        }
        if (!"OPEN".equalsIgnoreCase(program.status())) {
            throw new BusinessConflictException("Program is not open for admission: " + program.code());
        }
        if (program.remainingQuota() <= 0) {
            throw new BusinessConflictException("Program quota is full: " + program.code());
        }
        return program;
    }

    @SuppressWarnings("unused")
    private ProgramSummary verifyProgramFallback(UUID programId, Throwable ex) {
        if (ex instanceof AdmissionException admissionException) {
            throw admissionException;
        }
        log.warn("Program service unavailable while verifying programId={}: {}", programId, ex.getMessage());
        throw new AdmissionException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Program Service Unavailable",
                "Unable to verify program availability at the moment. Please try again later."
        );
    }

    public record ProgramSummary(
            UUID id,
            String code,
            String name,
            String status,
            int remainingQuota
    ) {
    }
}
