package com.admission.applicant.service;

import com.admission.applicant.entity.Applicant;
import com.admission.applicant.entity.Role;
import com.admission.applicant.repository.ApplicantRepository;
import com.admission.common.exception.ForbiddenAccessException;
import com.admission.common.security.CurrentUser;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ApplicantServiceTest {

    @Test
    void getProfile_shouldBlockOtherApplicant_BolaGuard() {
        ApplicantRepository repo = mock(ApplicantRepository.class);
        ApplicantService service = new ApplicantService(repo);
        UUID targetId = UUID.randomUUID();
        CurrentUser otherApplicant = new CurrentUser(UUID.randomUUID(), "other@example.com", Set.of("APPLICANT"));

        assertThatThrownBy(() -> service.getProfile(targetId, otherApplicant))
                .isInstanceOf(ForbiddenAccessException.class);
    }

    @Test
    void getProfile_shouldAllowAdminToReadAnyApplicant() {
        ApplicantRepository repo = mock(ApplicantRepository.class);
        UUID targetId = UUID.randomUUID();
        Applicant applicant = new Applicant(targetId, "stu@example.com", "hashed", "Student", "0901234567", Role.APPLICANT);
        when(repo.findById(targetId)).thenReturn(Optional.of(applicant));

        ApplicantService service = new ApplicantService(repo);
        CurrentUser admin = new CurrentUser(UUID.randomUUID(), "admin@example.com", Set.of("ADMIN"));

        var res = service.getProfile(targetId, admin);
        assertThat(res.id()).isEqualTo(targetId);
        assertThat(res.email()).isEqualTo("stu@example.com");
    }
}
