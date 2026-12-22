package com.admission.review.dto;

import com.admission.review.domain.ApplicationReview;
import com.admission.review.domain.ReviewStatus;

import java.time.Instant;
import java.util.UUID;

public record ReviewResponse(
        UUID id,
        UUID applicationId,
        UUID applicantId,
        ReviewStatus status,
        UUID reviewerId,
        Integer score,
        String reason,
        Instant createdAt,
        Instant updatedAt
) {
    public static ReviewResponse from(ApplicationReview review) {
        return new ReviewResponse(
                review.getId(),
                review.getApplicationId(),
                review.getApplicantId(),
                review.getStatus(),
                review.getReviewerId(),
                review.getScore(),
                review.getReason(),
                review.getCreatedAt(),
                review.getUpdatedAt()
        );
    }
}
