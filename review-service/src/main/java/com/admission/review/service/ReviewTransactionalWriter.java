package com.admission.review.service;

import com.admission.common.constants.KafkaTopics;
import com.admission.common.events.DocumentVerifiedEvent;
import com.admission.common.events.NotificationRequestedEvent;
import com.admission.common.events.ReviewCompletedEvent;
import com.admission.review.domain.ApplicationReview;
import com.admission.review.domain.OutboxEvent;
import com.admission.review.domain.ProcessedEvent;
import com.admission.review.domain.ReviewStatus;
import com.admission.review.dto.ReviewDecisionRequest;
import com.admission.review.repository.ApplicationReviewRepository;
import com.admission.review.repository.OutboxEventRepository;
import com.admission.review.repository.ProcessedEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Handles all atomic database writes (including Outbox events) without any remote Kafka or HTTP I/O.
 */
@Component
public class ReviewTransactionalWriter {

    private static final Logger log = LoggerFactory.getLogger(ReviewTransactionalWriter.class);
    private static final String AGGREGATE_TYPE_REVIEW = "APPLICATION_REVIEW";
    private static final String EVENT_TYPE_DOCUMENT_VERIFIED = "DocumentVerifiedEvent";
    private static final String NOTIFICATION_TYPE_ADMISSION_RESULT = "ADMISSION_RESULT";

    private final ApplicationReviewRepository reviewRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public ReviewTransactionalWriter(ApplicationReviewRepository reviewRepository,
                                     ProcessedEventRepository processedEventRepository,
                                     OutboxEventRepository outboxEventRepository,
                                     ObjectMapper objectMapper) {
        this.reviewRepository = reviewRepository;
        this.processedEventRepository = processedEventRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public boolean processDocumentVerified(DocumentVerifiedEvent event) {
        if (processedEventRepository.existsById(event.eventId())) {
            log.info("Skipping duplicate DocumentVerifiedEvent eventId={} applicationId={}",
                    event.eventId(), event.applicationId());
            return false;
        }

        Instant now = Instant.now();
        processedEventRepository.save(new ProcessedEvent(event.eventId(), EVENT_TYPE_DOCUMENT_VERIFIED, now));

        if (!event.complete()) {
            log.info("Skipping review creation for incomplete documents applicationId={} missingCount={}",
                    event.applicationId(),
                    event.missingDocuments() != null ? event.missingDocuments().size() : 0);
            return false;
        }

        if (reviewRepository.existsByApplicationId(event.applicationId())) {
            log.info("Review already exists for applicationId={}, skipping creation", event.applicationId());
            return false;
        }

        ApplicationReview review = new ApplicationReview(
                UUID.randomUUID(),
                event.applicationId(),
                event.applicantId(),
                ReviewStatus.PENDING,
                now,
                now
        );
        reviewRepository.save(review);
        log.info("Created PENDING review reviewId={} applicationId={}", review.getId(), review.getApplicationId());
        return true;
    }

    @Transactional
    public ApplicationReview recordDecisionAndQueueOutbox(ApplicationReview review,
                                                        UUID reviewerId,
                                                        ReviewDecisionRequest request,
                                                        String correlationId) {
        Instant now = Instant.now();
        review.recordDecision(request.decision(), reviewerId, request.score(), request.reason(), now);
        ApplicationReview saved = reviewRepository.save(review);

        String decisionName = saved.getStatus().name();
        String key = saved.getApplicationId().toString();

        ReviewCompletedEvent reviewCompletedEvent = new ReviewCompletedEvent(
                UUID.randomUUID(),
                saved.getApplicationId(),
                saved.getApplicantId(),
                decisionName,
                saved.getReason(),
                correlationId,
                now
        );

        String notificationMessage = buildResultMessage(saved.getApplicationId(), saved.getStatus(), saved.getReason());
        NotificationRequestedEvent notificationEvent = new NotificationRequestedEvent(
                UUID.randomUUID(),
                saved.getApplicantId(),
                saved.getApplicationId(),
                NOTIFICATION_TYPE_ADMISSION_RESULT,
                notificationMessage,
                correlationId,
                now
        );

        outboxEventRepository.save(new OutboxEvent(
                UUID.randomUUID(),
                AGGREGATE_TYPE_REVIEW,
                saved.getId(),
                KafkaTopics.REVIEW_COMPLETED,
                key,
                serialize(reviewCompletedEvent),
                now
        ));

        outboxEventRepository.save(new OutboxEvent(
                UUID.randomUUID(),
                AGGREGATE_TYPE_REVIEW,
                saved.getId(),
                KafkaTopics.NOTIFICATION_REQUESTED,
                key,
                serialize(notificationEvent),
                now
        ));

        log.info("Recorded decision={} and queued 2 outbox events for applicationId={}",
                decisionName, saved.getApplicationId());
        return saved;
    }

    @Transactional
    public void markOutboxPublished(UUID outboxEventId) {
        outboxEventRepository.findById(outboxEventId).ifPresent(event -> {
            event.markPublished(Instant.now());
            outboxEventRepository.save(event);
        });
    }

    @Transactional
    public void incrementOutboxRetry(UUID outboxEventId) {
        outboxEventRepository.findById(outboxEventId).ifPresent(event -> {
            event.incrementRetry();
            outboxEventRepository.save(event);
        });
    }

    private String serialize(Object event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox event payload", ex);
        }
    }

    private String buildResultMessage(UUID applicationId, ReviewStatus status, String reason) {
        String base = "Your admission application " + applicationId + " has been " + status.name() + ".";
        if (reason != null && !reason.isBlank()) {
            return base + " Reason: " + reason.trim();
        }
        return base;
    }
}
