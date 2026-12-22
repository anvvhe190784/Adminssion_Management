package com.admission.application.listener;

import com.admission.application.domain.ApplicationStatus;
import com.admission.application.entity.AdmissionApplication;
import com.admission.application.entity.ProcessedEvent;
import com.admission.application.repository.AdmissionApplicationRepository;
import com.admission.application.repository.ProcessedEventRepository;
import com.admission.application.service.ApplicationTransactionalWriter;
import com.admission.common.constants.HeaderConstants;
import com.admission.common.constants.KafkaTopics;
import com.admission.common.events.DocumentVerifiedEvent;
import com.admission.common.events.ReviewCompletedEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Component
public class ApplicationStatusSyncListener {

    private static final Logger log = LoggerFactory.getLogger(ApplicationStatusSyncListener.class);

    private final AdmissionApplicationRepository applicationRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final ApplicationTransactionalWriter transactionalWriter;
    private final ObjectMapper objectMapper;

    public ApplicationStatusSyncListener(AdmissionApplicationRepository applicationRepository,
                                         ProcessedEventRepository processedEventRepository,
                                         ApplicationTransactionalWriter transactionalWriter,
                                         ObjectMapper objectMapper) {
        this.applicationRepository = applicationRepository;
        this.processedEventRepository = processedEventRepository;
        this.transactionalWriter = transactionalWriter;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = KafkaTopics.DOCUMENT_VERIFIED, groupId = "application-service-group")
    @Transactional
    public void onDocumentVerified(String payload) {
        DocumentVerifiedEvent event = deserialize(payload, DocumentVerifiedEvent.class);
        runWithCorrelationId(event.correlationId(), () -> {
            if (event.eventId() == null) {
                throw new IllegalArgumentException("DocumentVerifiedEvent.eventId must not be null");
            }
            if (processedEventRepository.existsById(event.eventId())) {
                log.info("Skipping duplicate DOCUMENT_VERIFIED event eventId={} applicationId={}",
                        event.eventId(), event.applicationId());
                return;
            }

            AdmissionApplication application = applicationRepository.findById(event.applicationId())
                    .orElse(null);
            if (application == null) {
                log.warn("Application not found for DOCUMENT_VERIFIED eventId={} applicationId={}",
                        event.eventId(), event.applicationId());
                processedEventRepository.save(new ProcessedEvent(event.eventId(), KafkaTopics.DOCUMENT_VERIFIED));
                return;
            }

            ApplicationStatus current = application.getStatus();
            if (event.complete()) {
                if (current == ApplicationStatus.SUBMITTED) {
                    transactionalWriter.updateStatus(application.getId(), ApplicationStatus.DOCUMENT_CHECKING,
                            "Documents verified");
                    transactionalWriter.updateStatus(application.getId(), ApplicationStatus.UNDER_REVIEW,
                            "All required documents verified");
                } else if (current == ApplicationStatus.DOCUMENT_CHECKING) {
                    transactionalWriter.updateStatus(application.getId(), ApplicationStatus.UNDER_REVIEW,
                            "All required documents verified");
                } else {
                    log.info("Ignoring DOCUMENT_VERIFIED(complete=true) for applicationId={} in status={}",
                            application.getId(), current);
                }
            } else {
                String missingNote = event.missingDocuments() != null && !event.missingDocuments().isEmpty()
                        ? "Missing documents: " + String.join(", ", event.missingDocuments())
                        : "Required documents incomplete";
                if (current == ApplicationStatus.SUBMITTED) {
                    transactionalWriter.updateStatus(application.getId(), ApplicationStatus.DOCUMENT_CHECKING,
                            missingNote);
                } else {
                    log.info("Keeping applicationId={} in status={} for incomplete documents",
                            application.getId(), current);
                }
            }

            processedEventRepository.save(new ProcessedEvent(event.eventId(), KafkaTopics.DOCUMENT_VERIFIED));
            log.info("Synced DOCUMENT_VERIFIED eventId={} applicationId={} complete={}",
                    event.eventId(), event.applicationId(), event.complete());
        });
    }

    @KafkaListener(topics = KafkaTopics.REVIEW_COMPLETED, groupId = "application-service-group")
    @Transactional
    public void onReviewCompleted(String payload) {
        ReviewCompletedEvent event = deserialize(payload, ReviewCompletedEvent.class);
        runWithCorrelationId(event.correlationId(), () -> {
            if (event.eventId() == null) {
                throw new IllegalArgumentException("ReviewCompletedEvent.eventId must not be null");
            }
            if (processedEventRepository.existsById(event.eventId())) {
                log.info("Skipping duplicate REVIEW_COMPLETED event eventId={} applicationId={}",
                        event.eventId(), event.applicationId());
                return;
            }

            ApplicationStatus targetStatus = parseDecision(event.decision());
            AdmissionApplication application = applicationRepository.findById(event.applicationId())
                    .orElse(null);
            if (application == null) {
                log.warn("Application not found for REVIEW_COMPLETED eventId={} applicationId={}",
                        event.eventId(), event.applicationId());
                processedEventRepository.save(new ProcessedEvent(event.eventId(), KafkaTopics.REVIEW_COMPLETED));
                return;
            }

            if (application.getStatus() == ApplicationStatus.UNDER_REVIEW) {
                transactionalWriter.updateStatus(application.getId(), targetStatus, event.reason());
            } else {
                log.info("Ignoring REVIEW_COMPLETED for applicationId={} in status={} target={}",
                        application.getId(), application.getStatus(), targetStatus);
            }

            processedEventRepository.save(new ProcessedEvent(event.eventId(), KafkaTopics.REVIEW_COMPLETED));
            log.info("Synced REVIEW_COMPLETED eventId={} applicationId={} decision={}",
                    event.eventId(), event.applicationId(), targetStatus);
        });
    }

    private ApplicationStatus parseDecision(String decision) {
        if (decision == null) {
            throw new IllegalArgumentException("ReviewCompletedEvent.decision must not be null");
        }
        String normalized = decision.trim().toUpperCase(Locale.ROOT);
        if ("APPROVED".equals(normalized)) {
            return ApplicationStatus.APPROVED;
        }
        if ("REJECTED".equals(normalized)) {
            return ApplicationStatus.REJECTED;
        }
        throw new IllegalArgumentException("Unsupported review decision: " + decision);
    }

    private <T> T deserialize(String payload, Class<T> targetType) {
        try {
            return objectMapper.readValue(payload, targetType);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Failed to deserialize " + targetType.getSimpleName() + " payload", ex);
        }
    }

    private void runWithCorrelationId(String correlationId, Runnable action) {
        String previous = MDC.get(HeaderConstants.MDC_CORRELATION_ID);
        try {
            if (correlationId != null && !correlationId.isBlank()) {
                MDC.put(HeaderConstants.MDC_CORRELATION_ID, correlationId);
            }
            action.run();
        } finally {
            if (previous != null) {
                MDC.put(HeaderConstants.MDC_CORRELATION_ID, previous);
            } else {
                MDC.remove(HeaderConstants.MDC_CORRELATION_ID);
            }
        }
    }
}
