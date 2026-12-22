package com.admission.review.service;

import com.admission.common.constants.HeaderConstants;
import com.admission.common.exception.BusinessConflictException;
import com.admission.common.exception.ResourceNotFoundException;
import com.admission.common.security.CurrentUser;
import com.admission.review.domain.ApplicationReview;
import com.admission.review.domain.ReviewStatus;
import com.admission.review.dto.ReviewDecisionRequest;
import com.admission.review.dto.ReviewResponse;
import com.admission.review.repository.ApplicationReviewRepository;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ReviewService {

    private static final int MIN_PAGE_SIZE = 1;
    private static final int MAX_PAGE_SIZE = 50;

    private final ApplicationReviewRepository reviewRepository;
    private final ReviewTransactionalWriter transactionalWriter;

    public ReviewService(ApplicationReviewRepository reviewRepository,
                         ReviewTransactionalWriter transactionalWriter) {
        this.reviewRepository = reviewRepository;
        this.transactionalWriter = transactionalWriter;
    }

    @Transactional(readOnly = true)
    public Page<ReviewResponse> listReviews(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.max(MIN_PAGE_SIZE, Math.min(size, MAX_PAGE_SIZE));
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));
        return reviewRepository.findAll(pageable).map(ReviewResponse::from);
    }

    @Transactional(readOnly = true)
    public ReviewResponse getByApplicationId(UUID applicationId, CurrentUser user) {
        ApplicationReview review = reviewRepository.findByApplicationId(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Review not found for applicationId: " + applicationId));
        user.requireOwnerOrStaff(review.getApplicantId());
        return ReviewResponse.from(review);
    }

    public ReviewResponse submitDecision(UUID applicationId, CurrentUser reviewer, ReviewDecisionRequest request) {
        if (request.decision() != ReviewStatus.APPROVED && request.decision() != ReviewStatus.REJECTED) {
            throw new IllegalArgumentException("Decision must be APPROVED or REJECTED");
        }

        ApplicationReview review = reviewRepository.findByApplicationId(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Review not found for applicationId: " + applicationId));

        if (review.getStatus() != ReviewStatus.PENDING) {
            throw new BusinessConflictException(
                    "Application review " + applicationId + " has already been decided with status "
                            + review.getStatus());
        }

        String correlationId = MDC.get(HeaderConstants.MDC_CORRELATION_ID);
        ApplicationReview saved = transactionalWriter.recordDecisionAndQueueOutbox(
                review,
                reviewer.userId(),
                request,
                correlationId
        );
        return ReviewResponse.from(saved);
    }
}
