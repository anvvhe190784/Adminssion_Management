package com.admission.application.entity;

import com.admission.application.domain.ApplicationStatus;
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
@Table(name = "applications")
public class AdmissionApplication {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "applicant_id", nullable = false)
    private UUID applicantId;

    @Column(name = "program_id", nullable = false)
    private UUID programId;

    @Column(name = "idempotency_key", unique = true, columnDefinition = "text")
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, columnDefinition = "text")
    private ApplicationStatus status;

    @Column(name = "note", columnDefinition = "text")
    private String note;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AdmissionApplication() {
    }

    public AdmissionApplication(UUID id, UUID applicantId, UUID programId, String idempotencyKey, String note) {
        Instant now = Instant.now();
        this.id = id;
        this.applicantId = applicantId;
        this.programId = programId;
        this.idempotencyKey = idempotencyKey;
        this.status = ApplicationStatus.DRAFT;
        this.note = note;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void transitionTo(ApplicationStatus target) {
        this.status.validateTransition(target);
        this.status = target;
        Instant now = Instant.now();
        if (target == ApplicationStatus.SUBMITTED) {
            this.submittedAt = now;
        }
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getApplicantId() {
        return applicantId;
    }

    public UUID getProgramId() {
        return programId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
        this.updatedAt = Instant.now();
    }

    public Instant getSubmittedAt() {
        return submittedAt;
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
