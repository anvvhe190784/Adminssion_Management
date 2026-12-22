package com.admission.document.service;

import com.admission.common.constants.KafkaTopics;
import com.admission.common.events.ApplicationSubmittedEvent;
import com.admission.common.events.DocumentVerifiedEvent;
import com.admission.common.events.NotificationRequestedEvent;
import com.admission.common.exception.ForbiddenAccessException;
import com.admission.common.security.CurrentUser;
import com.admission.document.domain.DocumentStatus;
import com.admission.document.dto.DocumentItemUpdate;
import com.admission.document.dto.VerifyDocumentsRequest;
import com.admission.document.entity.DocumentChecklist;
import com.admission.document.entity.OutboxEvent;
import com.admission.document.repository.DocumentChecklistRepository;
import com.admission.document.repository.OutboxEventRepository;
import com.admission.document.repository.ProcessedEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {

    @Mock
    private DocumentChecklistRepository checklistRepository;

    @Mock
    private ProcessedEventRepository processedEventRepository;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    private ObjectMapper objectMapper;
    private DocumentService documentService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        DocumentTransactionalWriter writer = new DocumentTransactionalWriter(
                checklistRepository,
                processedEventRepository,
                outboxEventRepository,
                objectMapper
        );
        documentService = new DocumentService(checklistRepository, writer);
    }

    @Test
    void duplicateSubmittedEventIsIgnored() {
        UUID eventId = UUID.randomUUID();
        ApplicationSubmittedEvent event = new ApplicationSubmittedEvent(
                eventId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "corr-dup-1",
                Instant.now()
        );
        when(processedEventRepository.existsById(eventId)).thenReturn(true);

        boolean created = documentService.handleApplicationSubmitted(event);

        assertThat(created).isFalse();
        verify(processedEventRepository, never()).save(any());
        verify(checklistRepository, never()).saveAll(any());
    }

    @Test
    void completeVerificationWritesOnlyDocumentVerifiedEvent() throws Exception {
        UUID applicationId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        List<DocumentChecklist> checklist = List.of(
                new DocumentChecklist(UUID.randomUUID(), applicationId, applicantId, "APPLICATION_FORM"),
                new DocumentChecklist(UUID.randomUUID(), applicationId, applicantId, "HIGH_SCHOOL_TRANSCRIPT"),
                new DocumentChecklist(UUID.randomUUID(), applicationId, applicantId, "ID_CARD")
        );
        when(checklistRepository.findByApplicationIdOrderByDocumentTypeAsc(applicationId))
                .thenReturn(checklist);

        VerifyDocumentsRequest request = new VerifyDocumentsRequest(List.of(
                new DocumentItemUpdate("APPLICATION_FORM", DocumentStatus.VERIFIED),
                new DocumentItemUpdate("HIGH_SCHOOL_TRANSCRIPT", DocumentStatus.VERIFIED),
                new DocumentItemUpdate("ID_CARD", DocumentStatus.VERIFIED)
        ));

        documentService.verifyDocuments(applicationId, request);

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository, times(1)).save(captor.capture());

        OutboxEvent saved = captor.getValue();
        assertThat(saved.getTopic()).isEqualTo(KafkaTopics.DOCUMENT_VERIFIED);
        DocumentVerifiedEvent event = objectMapper.readValue(saved.getPayload(), DocumentVerifiedEvent.class);
        assertThat(event.complete()).isTrue();
        assertThat(event.missingDocuments()).isEmpty();
        assertThat(event.applicationId()).isEqualTo(applicationId);
        assertThat(event.applicantId()).isEqualTo(applicantId);
    }

    @Test
    void incompleteVerificationWritesBothDocumentVerifiedAndNotificationRequestedEvents() throws Exception {
        UUID applicationId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        List<DocumentChecklist> checklist = List.of(
                new DocumentChecklist(UUID.randomUUID(), applicationId, applicantId, "APPLICATION_FORM"),
                new DocumentChecklist(UUID.randomUUID(), applicationId, applicantId, "HIGH_SCHOOL_TRANSCRIPT"),
                new DocumentChecklist(UUID.randomUUID(), applicationId, applicantId, "ID_CARD")
        );
        when(checklistRepository.findByApplicationIdOrderByDocumentTypeAsc(applicationId))
                .thenReturn(checklist);

        VerifyDocumentsRequest request = new VerifyDocumentsRequest(List.of(
                new DocumentItemUpdate("APPLICATION_FORM", DocumentStatus.VERIFIED),
                new DocumentItemUpdate("HIGH_SCHOOL_TRANSCRIPT", DocumentStatus.MISSING),
                new DocumentItemUpdate("ID_CARD", DocumentStatus.VERIFIED)
        ));

        documentService.verifyDocuments(applicationId, request);

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository, times(2)).save(captor.capture());

        List<OutboxEvent> savedEvents = captor.getAllValues();
        assertThat(savedEvents).extracting(OutboxEvent::getTopic)
                .containsExactly(KafkaTopics.DOCUMENT_VERIFIED, KafkaTopics.NOTIFICATION_REQUESTED);

        DocumentVerifiedEvent verifiedEvent = objectMapper.readValue(
                savedEvents.get(0).getPayload(), DocumentVerifiedEvent.class);
        assertThat(verifiedEvent.complete()).isFalse();
        assertThat(verifiedEvent.missingDocuments()).containsExactly("HIGH_SCHOOL_TRANSCRIPT");

        NotificationRequestedEvent notificationEvent = objectMapper.readValue(
                savedEvents.get(1).getPayload(), NotificationRequestedEvent.class);
        assertThat(notificationEvent.type()).isEqualTo("MISSING_DOCUMENTS");
        assertThat(notificationEvent.applicantId()).isEqualTo(applicantId);
        assertThat(notificationEvent.applicationId()).isEqualTo(applicationId);
        assertThat(notificationEvent.message()).contains("HIGH_SCHOOL_TRANSCRIPT");
    }

    @Test
    void getByApplicationIdRejectsUnauthorizedApplicant() {
        UUID applicationId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID otherApplicantId = UUID.randomUUID();
        List<DocumentChecklist> checklist = List.of(
                new DocumentChecklist(UUID.randomUUID(), applicationId, ownerId, "ID_CARD")
        );
        when(checklistRepository.findByApplicationIdOrderByDocumentTypeAsc(applicationId))
                .thenReturn(checklist);

        CurrentUser unauthorized = new CurrentUser(otherApplicantId, "other@example.com", Set.of("APPLICANT"));

        assertThatThrownBy(() -> documentService.getByApplicationId(applicationId, unauthorized))
                .isInstanceOf(ForbiddenAccessException.class);
    }
}
