package com.admission.review.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "application_reviews")
public class ApplicationReview {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "application_id", nullable = false, unique = true, updatable = false)
    private UUID applicationId;

    @Column(name = "applicant_id", nullable = false, updatable = false)
    private UUID applicantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, columnDefinition = "text")
    private ReviewStatus status;

    @Column(name = "reviewer_id")
    private UUID reviewerId;

    @Column(name = "score")
    private Integer score;

    @Column(name = "reason", columnDefinition = "text")
    private String reason;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ApplicationReview() {
    }

    public ApplicationReview(UUID id,
                             UUID applicationId,
                             UUID applicantId,
                             ReviewStatus status,
                             Instant createdAt,
                             Instant updatedAt) {
        this.id = id;
        this.applicationId = applicationId;
        this.applicantId = applicantId;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public void recordDecision(ReviewStatus decision, UUID reviewerId, Integer score, String reason, Instant updatedAt) {
        this.status = decision;
        this.reviewerId = reviewerId;
        this.score = score;
        this.reason = reason;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getApplicationId() {
        return applicationId;
    }

    public UUID getApplicantId() {
        return applicantId;
    }

    public ReviewStatus getStatus() {
        return status;
    }

    public UUID getReviewerId() {
        return reviewerId;
    }

    public Integer getScore() {
        return score;
    }

    public String getReason() {
        return reason;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
