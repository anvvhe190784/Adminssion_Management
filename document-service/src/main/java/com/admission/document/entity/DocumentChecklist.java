package com.admission.document.entity;

import com.admission.document.domain.DocumentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "document_checklists",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_document_checklists_app_type",
                columnNames = {"application_id", "document_type"}
        )
)
public class DocumentChecklist {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "application_id", nullable = false, updatable = false)
    private UUID applicationId;

    @Column(name = "applicant_id", nullable = false, updatable = false)
    private UUID applicantId;

    @Column(name = "document_type", nullable = false, updatable = false, columnDefinition = "text")
    private String documentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, columnDefinition = "text")
    private DocumentStatus status;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DocumentChecklist() {
    }

    public DocumentChecklist(UUID id, UUID applicationId, UUID applicantId, String documentType) {
        Instant now = Instant.now();
        this.id = id;
        this.applicationId = applicationId;
        this.applicantId = applicantId;
        this.documentType = documentType;
        this.status = DocumentStatus.PENDING;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateStatus(DocumentStatus newStatus) {
        this.status = newStatus;
        this.updatedAt = Instant.now();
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

    public String getDocumentType() {
        return documentType;
    }

    public DocumentStatus getStatus() {
        return status;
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
