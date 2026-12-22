package com.admission.application.service;

import com.admission.application.client.ProgramServiceClient;
import com.admission.application.dto.ApplicationResponse;
import com.admission.application.dto.CreateApplicationRequest;
import com.admission.application.entity.AdmissionApplication;
import com.admission.application.repository.AdmissionApplicationRepository;
import com.admission.common.exception.ForbiddenAccessException;
import com.admission.common.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {

    @Mock
    private AdmissionApplicationRepository applicationRepository;

    @Mock
    private ApplicationTransactionalWriter writer;

    @Mock
    private ProgramServiceClient programServiceClient;

    @InjectMocks
    private ApplicationService applicationService;

    @Test
    void createApplicationDeduplicatesByIdempotencyKey() {
        UUID applicantId = UUID.randomUUID();
        UUID programId = UUID.randomUUID();
        UUID existingId = UUID.randomUUID();
        CurrentUser user = new CurrentUser(applicantId, "alice@example.com", Set.of("APPLICANT"));
        AdmissionApplication existing = new AdmissionApplication(existingId, applicantId, programId, "idem-1", "note");

        when(applicationRepository.findByIdempotencyKey("idem-1")).thenReturn(Optional.of(existing));

        ApplicationResponse response = applicationService.createApplication(
                new CreateApplicationRequest(programId, "note"),
                "idem-1",
                user
        );

        assertEquals(existingId, response.id());
        verify(programServiceClient, never()).verifyProgramOpen(any());
        verify(writer, never()).createDraft(any(), any(), any(), any());
    }

    @Test
    void getApplicationRejectsDifferentApplicant() {
        UUID ownerId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        AdmissionApplication existing = new AdmissionApplication(appId, ownerId, UUID.randomUUID(), null, null);
        CurrentUser otherUser = new CurrentUser(otherUserId, "bob@example.com", Set.of("APPLICANT"));

        when(applicationRepository.findById(appId)).thenReturn(Optional.of(existing));

        assertThrows(ForbiddenAccessException.class, () -> applicationService.getApplication(appId, otherUser));
    }

    @Test
    void submitApplicationVerifiesProgramBeforeTransactionalWrite() {
        UUID applicantId = UUID.randomUUID();
        UUID programId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        AdmissionApplication draft = new AdmissionApplication(appId, applicantId, programId, null, null);
        CurrentUser owner = new CurrentUser(applicantId, "alice@example.com", Set.of("APPLICANT"));

        when(applicationRepository.findById(appId)).thenReturn(Optional.of(draft));
        when(programServiceClient.verifyProgramOpen(programId)).thenReturn(
                new ProgramServiceClient.ProgramSummary(programId, "CS101", "Computer Science", "OPEN", 10)
        );
        when(writer.markSubmittedWithOutbox(appId)).thenReturn(draft);

        applicationService.submitApplication(appId, owner);

        InOrder order = inOrder(programServiceClient, writer);
        order.verify(programServiceClient).verifyProgramOpen(programId);
        order.verify(writer).markSubmittedWithOutbox(appId);
    }

    @Test
    void listApplicationsCapsPageSizeAt50AndFiltersForApplicant() {
        UUID applicantId = UUID.randomUUID();
        CurrentUser applicant = new CurrentUser(applicantId, "alice@example.com", Set.of("APPLICANT"));

        when(applicationRepository.findByApplicantId(eq(applicantId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        Page<ApplicationResponse> result = applicationService.listApplications(0, 500, applicant);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(applicationRepository).findByApplicantId(eq(applicantId), pageableCaptor.capture());
        assertEquals(50, pageableCaptor.getValue().getPageSize());
        assertEquals(0, result.getTotalElements());
    }
}
