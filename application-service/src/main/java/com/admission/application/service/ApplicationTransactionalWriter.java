package com.admission.application.service;

import com.admission.application.domain.ApplicationStatus;
import com.admission.application.entity.AdmissionApplication;
import com.admission.application.entity.OutboxEvent;
import com.admission.application.repository.AdmissionApplicationRepository;
import com.admission.application.repository.OutboxEventRepository;
import com.admission.common.constants.HeaderConstants;
import com.admission.common.constants.KafkaTopics;
import com.admission.common.events.ApplicationSubmittedEvent;
import com.admission.common.exception.BusinessConflictException;
import com.admission.common.exception.ResourceNotFoundException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Pure database transactional boundary. Contains ZERO remote HTTP or Kafka I/O calls.
 */
@Service
public class ApplicationTransactionalWriter {

    private final AdmissionApplicationRepository applicationRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public ApplicationTransactionalWriter(AdmissionApplicationRepository applicationRepository,
                                          OutboxEventRepository outboxEventRepository,
                                          ObjectMapper objectMapper) {
        this.applicationRepository = applicationRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AdmissionApplication createDraft(UUID applicantId, UUID programId, String idempotencyKey, String note) {
        AdmissionApplication application = new AdmissionApplication(
                UUID.randomUUID(),
                applicantId,
                programId,
                idempotencyKey,
                note
        );
        try {
            return applicationRepository.saveAndFlush(application);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessConflictException("An active application already exists for this program");
        }
    }

    @Transactional
    public AdmissionApplication markSubmittedWithOutbox(UUID applicationId) {
        AdmissionApplication application = getRequired(applicationId);
        application.transitionTo(ApplicationStatus.SUBMITTED);
        AdmissionApplication saved = applicationRepository.save(application);

        String correlationId = MDC.get(HeaderConstants.MDC_CORRELATION_ID);
        ApplicationSubmittedEvent event = new ApplicationSubmittedEvent(
                UUID.randomUUID(),
                saved.getId(),
                saved.getApplicantId(),
                saved.getProgramId(),
                correlationId != null ? correlationId : "",
                Instant.now()
        );
        outboxEventRepository.save(new OutboxEvent(
                event.eventId(),
                saved.getId(),
                KafkaTopics.APPLICATION_SUBMITTED,
                saved.getId().toString(),
                serialize(event)
        ));
        return saved;
    }

    @Transactional
    public AdmissionApplication updateStatus(UUID applicationId, ApplicationStatus targetStatus, String note) {
        AdmissionApplication application = getRequired(applicationId);
        application.transitionTo(targetStatus);
        if (note != null) {
            application.setNote(note);
        }
        return applicationRepository.save(application);
    }

    @Transactional
    public AdmissionApplication cancelApplication(UUID applicationId) {
        AdmissionApplication application = getRequired(applicationId);
        application.transitionTo(ApplicationStatus.CANCELLED);
        return applicationRepository.save(application);
    }

    @Transactional
    public void markOutboxPublished(UUID outboxId) {
        outboxEventRepository.findById(outboxId).ifPresent(OutboxEvent::markPublished);
    }

    private AdmissionApplication getRequired(UUID applicationId) {
        return applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found: " + applicationId));
    }

    private String serialize(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox event payload", ex);
        }
    }
}
