package com.admission.application.service;

import com.admission.application.client.ProgramServiceClient;
import com.admission.application.domain.ApplicationStatus;
import com.admission.application.dto.ApplicationResponse;
import com.admission.application.dto.CreateApplicationRequest;
import com.admission.application.dto.UpdateStatusRequest;
import com.admission.application.entity.AdmissionApplication;
import com.admission.application.repository.AdmissionApplicationRepository;
import com.admission.common.exception.ResourceNotFoundException;
import com.admission.common.security.CurrentUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class ApplicationService {

    private static final int MIN_PAGE_SIZE = 1;
    private static final int MAX_PAGE_SIZE = 50;

    private final AdmissionApplicationRepository applicationRepository;
    private final ApplicationTransactionalWriter writer;
    private final ProgramServiceClient programServiceClient;

    public ApplicationService(AdmissionApplicationRepository applicationRepository,
                              ApplicationTransactionalWriter writer,
                              ProgramServiceClient programServiceClient) {
        this.applicationRepository = applicationRepository;
        this.writer = writer;
        this.programServiceClient = programServiceClient;
    }

    public ApplicationResponse createApplication(CreateApplicationRequest request,
                                                 String idempotencyKey,
                                                 CurrentUser currentUser) {
        String normalizedKey = (idempotencyKey != null && !idempotencyKey.isBlank())
                ? idempotencyKey.trim()
                : null;

        if (normalizedKey != null) {
            Optional<AdmissionApplication> existing = applicationRepository.findByIdempotencyKey(normalizedKey);
            if (existing.isPresent()) {
                currentUser.requireOwnerOrStaff(existing.get().getApplicantId());
                return ApplicationResponse.from(existing.get());
            }
        }

        // Verify program availability OUTSIDE any database transaction.
        programServiceClient.verifyProgramOpen(request.programId());

        AdmissionApplication created = writer.createDraft(
                currentUser.userId(),
                request.programId(),
                normalizedKey,
                request.note()
        );
        return ApplicationResponse.from(created);
    }

    public ApplicationResponse submitApplication(UUID applicationId, CurrentUser currentUser) {
        AdmissionApplication existing = getRequiredApplication(applicationId);
        currentUser.requireOwnerOrStaff(existing.getApplicantId());
        existing.getStatus().validateTransition(ApplicationStatus.SUBMITTED);

        // Verify program availability OUTSIDE any database transaction.
        programServiceClient.verifyProgramOpen(existing.getProgramId());

        AdmissionApplication submitted = writer.markSubmittedWithOutbox(applicationId);
        return ApplicationResponse.from(submitted);
    }

    public ApplicationResponse cancelApplication(UUID applicationId, CurrentUser currentUser) {
        AdmissionApplication existing = getRequiredApplication(applicationId);
        currentUser.requireOwnerOrStaff(existing.getApplicantId());
        existing.getStatus().validateTransition(ApplicationStatus.CANCELLED);

        return ApplicationResponse.from(writer.cancelApplication(applicationId));
    }

    public ApplicationResponse getApplication(UUID applicationId, CurrentUser currentUser) {
        AdmissionApplication application = getRequiredApplication(applicationId);
        currentUser.requireOwnerOrStaff(application.getApplicantId());
        return ApplicationResponse.from(application);
    }

    public Page<ApplicationResponse> listApplications(int page, int size, CurrentUser currentUser) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(MIN_PAGE_SIZE, size));
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<AdmissionApplication> results = currentUser.isStaff()
                ? applicationRepository.findAll(pageable)
                : applicationRepository.findByApplicantId(currentUser.userId(), pageable);
        return results.map(ApplicationResponse::from);
    }

    public ApplicationResponse updateStatus(UUID applicationId, UpdateStatusRequest request) {
        return ApplicationResponse.from(
                writer.updateStatus(applicationId, request.status(), request.note())
        );
    }

    private AdmissionApplication getRequiredApplication(UUID applicationId) {
        return applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found: " + applicationId));
    }
}
