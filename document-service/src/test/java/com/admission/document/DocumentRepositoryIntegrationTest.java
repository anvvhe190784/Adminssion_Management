package com.admission.document;

import com.admission.common.constants.KafkaTopics;
import com.admission.common.events.ApplicationSubmittedEvent;
import com.admission.document.domain.DocumentStatus;
import com.admission.document.dto.DocumentChecklistResponse;
import com.admission.document.dto.DocumentItemUpdate;
import com.admission.document.dto.VerifyDocumentsRequest;
import com.admission.document.entity.DocumentChecklist;
import com.admission.document.entity.OutboxEvent;
import com.admission.document.repository.DocumentChecklistRepository;
import com.admission.document.repository.OutboxEventRepository;
import com.admission.document.repository.ProcessedEventRepository;
import com.admission.document.service.DocumentService;
import com.admission.document.service.DocumentTransactionalWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "spring.kafka.listener.auto-startup=false",
        "spring.task.scheduling.enabled=false"
})
@Testcontainers(disabledWithoutDocker = true)
class DocumentRepositoryIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @MockitoBean
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private DocumentService documentService;

    @Autowired
    private DocumentChecklistRepository checklistRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @BeforeEach
    void cleanDatabase() {
        outboxEventRepository.deleteAll();
        checklistRepository.deleteAll();
        processedEventRepository.deleteAll();
    }

    @Test
    void handleApplicationSubmittedTwiceCreatesThreeChecklistItemsIdempotently() {
        UUID eventId = UUID.randomUUID();
        UUID applicationId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        UUID programId = UUID.randomUUID();
        ApplicationSubmittedEvent event = new ApplicationSubmittedEvent(
                eventId,
                applicationId,
                applicantId,
                programId,
                "corr-doc-1",
                Instant.now()
        );

        boolean first = documentService.handleApplicationSubmitted(event);
        boolean second = documentService.handleApplicationSubmitted(event);

        assertThat(first).isTrue();
        assertThat(second).isFalse();
        assertThat(processedEventRepository.existsById(eventId)).isTrue();

        List<DocumentChecklist> items = checklistRepository.findByApplicationIdOrderByDocumentTypeAsc(applicationId);
        assertThat(items).hasSize(3);
        assertThat(items)
                .extracting(DocumentChecklist::getDocumentType)
                .containsExactlyInAnyOrderElementsOf(DocumentTransactionalWriter.REQUIRED_DOCUMENT_TYPES);
        assertThat(items)
                .extracting(DocumentChecklist::getStatus)
                .containsOnly(DocumentStatus.PENDING);
    }

    @Test
    void verifyDocumentsAllVerifiedWritesDocumentVerifiedEventToOutbox() {
        UUID applicationId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        ApplicationSubmittedEvent submittedEvent = new ApplicationSubmittedEvent(
                UUID.randomUUID(),
                applicationId,
                applicantId,
                UUID.randomUUID(),
                "corr-doc-2",
                Instant.now()
        );
        documentService.handleApplicationSubmitted(submittedEvent);

        VerifyDocumentsRequest request = new VerifyDocumentsRequest(List.of(
                new DocumentItemUpdate("ID_CARD", DocumentStatus.VERIFIED),
                new DocumentItemUpdate("HIGH_SCHOOL_TRANSCRIPT", DocumentStatus.VERIFIED),
                new DocumentItemUpdate("APPLICATION_FORM", DocumentStatus.VERIFIED)
        ));

        List<DocumentChecklistResponse> updated = documentService.verifyDocuments(applicationId, request);

        assertThat(updated).hasSize(3);
        assertThat(updated)
                .extracting(DocumentChecklistResponse::status)
                .containsOnly(DocumentStatus.VERIFIED);

        List<OutboxEvent> outboxEvents = outboxEventRepository.findAll();
        assertThat(outboxEvents).hasSize(1);
        OutboxEvent outbox = outboxEvents.getFirst();
        assertThat(outbox.getAggregateId()).isEqualTo(applicationId);
        assertThat(outbox.getTopic()).isEqualTo(KafkaTopics.DOCUMENT_VERIFIED);
        assertThat(outbox.getEventKey()).isEqualTo(applicationId.toString());
        assertThat(outbox.isPublished()).isFalse();
        assertThat(outbox.getPayload()).contains("\"complete\":true");
    }
}
