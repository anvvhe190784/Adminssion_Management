package com.admission.common.security;

import com.admission.common.exception.ForbiddenAccessException;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrentUserTest {

    @Test
    void requireOwnerOrStaff_shouldAllowOwner() {
        UUID ownerId = UUID.randomUUID();
        CurrentUser user = new CurrentUser(ownerId, "a@example.com", Set.of("APPLICANT"));

        assertThatCode(() -> user.requireOwnerOrStaff(ownerId)).doesNotThrowAnyException();
    }

    @Test
    void requireOwnerOrStaff_shouldAllowAdminOrReviewer() {
        UUID otherId = UUID.randomUUID();
        CurrentUser admin = new CurrentUser(UUID.randomUUID(), "admin@example.com", Set.of("ADMIN"));
        CurrentUser reviewer = new CurrentUser(UUID.randomUUID(), "rev@example.com", Set.of("REVIEWER"));

        assertThatCode(() -> admin.requireOwnerOrStaff(otherId)).doesNotThrowAnyException();
        assertThatCode(() -> reviewer.requireOwnerOrStaff(otherId)).doesNotThrowAnyException();
    }

    @Test
    void requireOwnerOrStaff_shouldDenyDifferentApplicant() {
        CurrentUser applicant = new CurrentUser(UUID.randomUUID(), "a@example.com", Set.of("APPLICANT"));

        assertThatThrownBy(() -> applicant.requireOwnerOrStaff(UUID.randomUUID()))
                .isInstanceOf(ForbiddenAccessException.class);
    }
}
