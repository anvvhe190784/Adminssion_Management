package com.admission.document.service;

import com.admission.common.constants.HeaderConstants;
import com.admission.common.constants.KafkaTopics;
import com.admission.common.events.ApplicationSubmittedEvent;
import com.admission.common.events.DocumentVerifiedEvent;
import com.admission.common.events.NotificationRequestedEvent;
import com.admission.common.exception.ResourceNotFoundException;
import com.admission.document.domain.DocumentStatus;
import com.admission.document.dto.DocumentItemUpdate;
import com.admission.document.dto.VerifyDocumentsRequest;
import com.admission.document.entity.DocumentChecklist;
import com.admission.document.entity.OutboxEvent;
import com.admission.document.entity.ProcessedEvent;
import com.admission.document.repository.DocumentChecklistRepository;
import com.admission.document.repository.OutboxEventRepository;
import com.admission.document.repository.ProcessedEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Pure database transactional boundary for document checklists and outbox events.
 * Contains ZERO remote HTTP or Kafka I/O calls.
 */
@Service
public class DocumentTransactionalWriter {

    public static final List<String> REQUIRED_DOCUMENT_TYPES = List.of(
            "ID_CARD",
            "HIGH_SCHOOL_TRANSCRIPT",
            "APPLICATION_FORM"
    );

    private final DocumentChecklistRepository checklistRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public DocumentTransactionalWriter(DocumentChecklistRepository checklistRepository,
                                       ProcessedEventRepository processedEventRepository,
                                       OutboxEventRepository outboxEventRepository,
                                       ObjectMapper objectMapper) {
        this.checklistRepository = checklistRepository;
        this.processedEventRepository = processedEventRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public boolean createChecklistIfNotProcessed(ApplicationSubmittedEvent event) {
        if (processedEventRepository.existsById(event.eventId())) {
            return false;
        }
        processedEventRepository.save(new ProcessedEvent(event.eventId(), KafkaTopics.APPLICATION_SUBMITTED));

        List<DocumentChecklist> items = REQUIRED_DOCUMENT_TYPES.stream()
                .map(type -> new DocumentChecklist(
                        UUID.randomUUID(),
                        event.applicationId(),
                        event.applicantId(),
                        type
                ))
                .toList();
        checklistRepository.saveAll(items);
        return true;
    }

    @Transactional
    public List<DocumentChecklist> verifyDocumentsWithOutbox(UUID applicationId, VerifyDocumentsRequest request) {
        List<DocumentChecklist> checklist = checklistRepository.findByApplicationIdOrderByDocumentTypeAsc(applicationId);
        if (checklist.isEmpty()) {
            throw new ResourceNotFoundException("Document checklist not found for application: " + applicationId);
        }

        Map<String, DocumentChecklist> byType = checklist.stream()
                .collect(Collectors.toMap(DocumentChecklist::getDocumentType, Function.identity()));

        for (DocumentItemUpdate update : request.items()) {
            DocumentChecklist item = byType.get(update.documentType());
            if (item == null) {
                throw new ResourceNotFoundException(
                        "Document type '" + update.documentType() + "' not found for application: " + applicationId);
            }
            item.updateStatus(update.status());
        }
        checklistRepository.saveAll(checklist);

        UUID applicantId = checklist.getFirst().getApplicantId();
        List<String> missingDocuments = checklist.stream()
                .filter(item -> item.getStatus() != DocumentStatus.VERIFIED)
                .map(DocumentChecklist::getDocumentType)
                .toList();
        boolean complete = missingDocuments.isEmpty();

        String correlationId = MDC.get(HeaderConstants.MDC_CORRELATION_ID);
        String resolvedCorrelationId = correlationId != null ? correlationId : "";
        Instant now = Instant.now();

        DocumentVerifiedEvent verifiedEvent = new DocumentVerifiedEvent(
                UUID.randomUUID(),
                applicationId,
                applicantId,
                complete,
                missingDocuments,
                resolvedCorrelationId,
                now
        );
        outboxEventRepository.save(new OutboxEvent(
                verifiedEvent.eventId(),
                applicationId,
                KafkaTopics.DOCUMENT_VERIFIED,
                applicationId.toString(),
                serialize(verifiedEvent)
        ));

        if (!complete) {
            NotificationRequestedEvent notificationEvent = new NotificationRequestedEvent(
                    UUID.randomUUID(),
                    applicantId,
                    applicationId,
                    "MISSING_DOCUMENTS",
                    "Missing or unverified documents: " + String.join(", ", missingDocuments),
                    resolvedCorrelationId,
                    now
            );
            outboxEventRepository.save(new OutboxEvent(
                    notificationEvent.eventId(),
                    applicationId,
                    KafkaTopics.NOTIFICATION_REQUESTED,
                    applicationId.toString(),
                    serialize(notificationEvent)
            ));
        }

        return checklist;
    }

    @Transactional
    public void markOutboxPublished(UUID outboxId) {
        outboxEventRepository.findById(outboxId).ifPresent(OutboxEvent::markPublished);
    }

    private String serialize(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox event payload", ex);
        }
    }
}
