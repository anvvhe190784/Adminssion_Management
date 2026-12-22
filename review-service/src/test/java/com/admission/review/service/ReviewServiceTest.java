package com.admission.review.service;

import com.admission.common.constants.HeaderConstants;
import com.admission.common.constants.KafkaTopics;
import com.admission.common.events.DocumentVerifiedEvent;
import com.admission.common.events.NotificationRequestedEvent;
import com.admission.common.events.ReviewCompletedEvent;
import com.admission.common.exception.BusinessConflictException;
import com.admission.common.exception.ForbiddenAccessException;
import com.admission.common.security.CurrentUser;
import com.admission.review.domain.ApplicationReview;
import com.admission.review.domain.OutboxEvent;
import com.admission.review.domain.ProcessedEvent;
import com.admission.review.domain.ReviewStatus;
import com.admission.review.dto.ReviewDecisionRequest;
import com.admission.review.dto.ReviewResponse;
import com.admission.review.repository.ApplicationReviewRepository;
import com.admission.review.repository.OutboxEventRepository;
import com.admission.review.repository.ProcessedEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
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
class ReviewServiceTest {

    @Mock
    private ApplicationReviewRepository reviewRepository;

    @Mock
    private ProcessedEventRepository processedEventRepository;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    private ObjectMapper objectMapper;
    private ReviewTransactionalWriter transactionalWriter;
    private ReviewService reviewService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper()
                .findAndRegisterModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        transactionalWriter = new ReviewTransactionalWriter(
                reviewRepository,
                processedEventRepository,
                outboxEventRepository,
                objectMapper
        );
        reviewService = new ReviewService(reviewRepository, transactionalWriter);
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void duplicateDocumentVerifiedEventIsIgnored() {
        UUID eventId = UUID.randomUUID();
        DocumentVerifiedEvent event = new DocumentVerifiedEvent(
                eventId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                true,
                List.of(),
                "corr-dup",
                Instant.now()
        );
        when(processedEventRepository.existsById(eventId)).thenReturn(true);

        boolean created = transactionalWriter.processDocumentVerified(event);

        assertThat(created).isFalse();
        verify(processedEventRepository, never()).save(any(ProcessedEvent.class));
        verify(reviewRepository, never()).save(any(ApplicationReview.class));
    }

    @Test
    void incompleteDocumentVerifiedEventSkipsReviewCreation() {
        UUID eventId = UUID.randomUUID();
        DocumentVerifiedEvent event = new DocumentVerifiedEvent(
                eventId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                false,
                List.of("TRANSCRIPT"),
                "corr-inc",
                Instant.now()
        );
        when(processedEventRepository.existsById(eventId)).thenReturn(false);

        boolean created = transactionalWriter.processDocumentVerified(event);

        assertThat(created).isFalse();
        verify(processedEventRepository).save(any(ProcessedEvent.class));
        verify(reviewRepository, never()).save(any(ApplicationReview.class));
    }

    @Test
    void doubleDecisionThrowsBusinessConflictException() {
        UUID applicationId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        UUID reviewerId = UUID.randomUUID();
        ApplicationReview alreadyApproved = new ApplicationReview(
                UUID.randomUUID(),
                applicationId,
                applicantId,
                ReviewStatus.APPROVED,
                Instant.now(),
                Instant.now()
        );
        when(reviewRepository.findByApplicationId(applicationId)).thenReturn(Optional.of(alreadyApproved));

        CurrentUser reviewer = new CurrentUser(reviewerId, "reviewer@example.com", Set.of("REVIEWER"));
        ReviewDecisionRequest request = new ReviewDecisionRequest(ReviewStatus.REJECTED, 50, "Late change");

        assertThatThrownBy(() -> reviewService.submitDecision(applicationId, reviewer, request))
                .isInstanceOf(BusinessConflictException.class);
        verify(outboxEventRepository, never()).save(any(OutboxEvent.class));
    }

    @Test
    void validDecisionEmitsBothReviewCompletedAndNotificationOutboxEvents() throws Exception {
        UUID applicationId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        UUID reviewerId = UUID.randomUUID();
        ApplicationReview pending = new ApplicationReview(
                UUID.randomUUID(),
                applicationId,
                applicantId,
                ReviewStatus.PENDING,
                Instant.now(),
                Instant.now()
        );
        when(reviewRepository.findByApplicationId(applicationId)).thenReturn(Optional.of(pending));
        when(reviewRepository.save(any(ApplicationReview.class))).thenAnswer(inv -> inv.getArgument(0));
        MDC.put(HeaderConstants.MDC_CORRELATION_ID, "corr-123");

        CurrentUser reviewer = new CurrentUser(reviewerId, "reviewer@example.com", Set.of("REVIEWER"));
        ReviewDecisionRequest request = new ReviewDecisionRequest(ReviewStatus.APPROVED, 92, "Strong profile");

        ReviewResponse response = reviewService.submitDecision(applicationId, reviewer, request);

        assertThat(response.status()).isEqualTo(ReviewStatus.APPROVED);
        assertThat(response.reviewerId()).isEqualTo(reviewerId);
        assertThat(response.score()).isEqualTo(92);

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository, times(2)).save(captor.capture());

        List<OutboxEvent> events = captor.getAllValues();
        OutboxEvent reviewEvent = events.stream()
                .filter(e -> KafkaTopics.REVIEW_COMPLETED.equals(e.getTopic()))
                .findFirst()
                .orElseThrow();
        ReviewCompletedEvent completed = objectMapper.readValue(reviewEvent.getPayload(), ReviewCompletedEvent.class);
        assertThat(completed.applicationId()).isEqualTo(applicationId);
        assertThat(completed.applicantId()).isEqualTo(applicantId);
        assertThat(completed.decision()).isEqualTo("APPROVED");
        assertThat(completed.correlationId()).isEqualTo("corr-123");

        OutboxEvent notificationOutbox = events.stream()
                .filter(e -> KafkaTopics.NOTIFICATION_REQUESTED.equals(e.getTopic()))
                .findFirst()
                .orElseThrow();
        NotificationRequestedEvent notification = objectMapper.readValue(
                notificationOutbox.getPayload(), NotificationRequestedEvent.class);
        assertThat(notification.applicationId()).isEqualTo(applicationId);
        assertThat(notification.applicantId()).isEqualTo(applicantId);
        assertThat(notification.type()).isEqualTo("ADMISSION_RESULT");
        assertThat(notification.correlationId()).isEqualTo("corr-123");
    }

    @Test
    void getByApplicationIdEnforcesBolaOwnershipCheck() {
        UUID applicationId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID strangerId = UUID.randomUUID();
        ApplicationReview review = new ApplicationReview(
                UUID.randomUUID(),
                applicationId,
                ownerId,
                ReviewStatus.PENDING,
                Instant.now(),
                Instant.now()
        );
        when(reviewRepository.findByApplicationId(applicationId)).thenReturn(Optional.of(review));

        CurrentUser stranger = new CurrentUser(strangerId, "stranger@example.com", Set.of("APPLICANT"));
        assertThatThrownBy(() -> reviewService.getByApplicationId(applicationId, stranger))
                .isInstanceOf(ForbiddenAccessException.class);

        CurrentUser owner = new CurrentUser(ownerId, "owner@example.com", Set.of("APPLICANT"));
        assertThat(reviewService.getByApplicationId(applicationId, owner).applicationId()).isEqualTo(applicationId);

        CurrentUser admin = new CurrentUser(UUID.randomUUID(), "admin@example.com", Set.of("ADMIN"));
        assertThat(reviewService.getByApplicationId(applicationId, admin).applicationId()).isEqualTo(applicationId);
    }

    @Test
    void listReviewsCapsPageSizeAt50AndFloorsAt1() {
        when(reviewRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        Page<ReviewResponse> oversized = reviewService.listReviews(-2, 500);
        assertThat(oversized).isEmpty();

        reviewService.listReviews(0, 0);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(reviewRepository, times(2)).findAll(pageableCaptor.capture());

        List<Pageable> captured = pageableCaptor.getAllValues();
        assertThat(captured.get(0).getPageNumber()).isZero();
        assertThat(captured.get(0).getPageSize()).isEqualTo(50);
        assertThat(captured.get(1).getPageSize()).isEqualTo(1);
    }
}
