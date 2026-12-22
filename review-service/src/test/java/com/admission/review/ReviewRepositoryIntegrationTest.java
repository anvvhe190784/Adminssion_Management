package com.admission.review;

import com.admission.common.constants.KafkaTopics;
import com.admission.common.events.DocumentVerifiedEvent;
import com.admission.common.security.CurrentUser;
import com.admission.review.domain.ApplicationReview;
import com.admission.review.domain.OutboxEvent;
import com.admission.review.domain.ReviewStatus;
import com.admission.review.dto.ReviewDecisionRequest;
import com.admission.review.dto.ReviewResponse;
import com.admission.review.repository.ApplicationReviewRepository;
import com.admission.review.repository.OutboxEventRepository;
import com.admission.review.repository.ProcessedEventRepository;
import com.admission.review.service.ReviewService;
import com.admission.review.service.ReviewTransactionalWriter;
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
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "spring.kafka.listener.auto-startup=false",
        "spring.task.scheduling.enabled=false"
})
@Testcontainers(disabledWithoutDocker = true)
class ReviewRepositoryIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @MockitoBean
    private KafkaTemplate<Object, Object> kafkaTemplate;

    @Autowired
    private ReviewService reviewService;

    @Autowired
    private ReviewTransactionalWriter transactionalWriter;

    @Autowired
    private ApplicationReviewRepository reviewRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @BeforeEach
    void cleanDatabase() {
        outboxEventRepository.deleteAll();
        reviewRepository.deleteAll();
        processedEventRepository.deleteAll();
    }

    @Test
    void processDocumentVerifiedTwiceCreatesSingleReviewIdempotently() {
        UUID eventId = UUID.randomUUID();
        UUID applicationId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        DocumentVerifiedEvent event = new DocumentVerifiedEvent(
                eventId,
                applicationId,
                applicantId,
                true,
                List.of(),
                "corr-review-1",
                Instant.now()
        );

        boolean first = transactionalWriter.processDocumentVerified(event);
        boolean second = transactionalWriter.processDocumentVerified(event);

        assertThat(first).isTrue();
        assertThat(second).isFalse();
        assertThat(processedEventRepository.existsById(eventId)).isTrue();
        assertThat(reviewRepository.count()).isEqualTo(1L);

        ApplicationReview saved = reviewRepository.findByApplicationId(applicationId).orElseThrow();
        assertThat(saved.getApplicantId()).isEqualTo(applicantId);
        assertThat(saved.getStatus()).isEqualTo(ReviewStatus.PENDING);
    }

    @Test
    void submitDecisionApprovedUpdatesStatusAndWritesTwoOutboxEvents() {
        UUID applicationId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        DocumentVerifiedEvent event = new DocumentVerifiedEvent(
                UUID.randomUUID(),
                applicationId,
                applicantId,
                true,
                List.of(),
                "corr-review-2",
                Instant.now()
        );
        transactionalWriter.processDocumentVerified(event);

        UUID reviewerId = UUID.randomUUID();
        CurrentUser reviewer = new CurrentUser(reviewerId, "reviewer@example.com", Set.of("REVIEWER"));
        ReviewDecisionRequest request = new ReviewDecisionRequest(ReviewStatus.APPROVED, 92, "Strong academic record");

        ReviewResponse response = reviewService.submitDecision(applicationId, reviewer, request);

        assertThat(response.status()).isEqualTo(ReviewStatus.APPROVED);
        assertThat(response.reviewerId()).isEqualTo(reviewerId);
        assertThat(response.score()).isEqualTo(92);
        assertThat(response.reason()).isEqualTo("Strong academic record");

        ApplicationReview persisted = reviewRepository.findByApplicationId(applicationId).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(ReviewStatus.APPROVED);

        List<OutboxEvent> outboxEvents = outboxEventRepository.findAll();
        assertThat(outboxEvents).hasSize(2);
        assertThat(outboxEvents)
                .extracting(OutboxEvent::getTopic)
                .containsExactlyInAnyOrder(KafkaTopics.REVIEW_COMPLETED, KafkaTopics.NOTIFICATION_REQUESTED);
        assertThat(outboxEvents)
                .extracting(OutboxEvent::getAggregateId)
                .containsOnly(persisted.getId());
        assertThat(outboxEvents)
                .extracting(OutboxEvent::isPublished)
                .containsOnly(false);
    }
}
