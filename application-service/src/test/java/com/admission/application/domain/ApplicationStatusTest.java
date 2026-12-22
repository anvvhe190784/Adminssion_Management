package com.admission.application.domain;

import com.admission.common.exception.InvalidStateTransitionException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApplicationStatusTest {

    @Test
    void allowsValidTransitions() {
        assertTrue(ApplicationStatus.DRAFT.canTransitionTo(ApplicationStatus.SUBMITTED));
        assertTrue(ApplicationStatus.DRAFT.canTransitionTo(ApplicationStatus.CANCELLED));
        assertTrue(ApplicationStatus.SUBMITTED.canTransitionTo(ApplicationStatus.DOCUMENT_CHECKING));
        assertTrue(ApplicationStatus.DOCUMENT_CHECKING.canTransitionTo(ApplicationStatus.UNDER_REVIEW));
        assertTrue(ApplicationStatus.DOCUMENT_CHECKING.canTransitionTo(ApplicationStatus.REJECTED));
        assertTrue(ApplicationStatus.UNDER_REVIEW.canTransitionTo(ApplicationStatus.APPROVED));
        assertTrue(ApplicationStatus.UNDER_REVIEW.canTransitionTo(ApplicationStatus.REJECTED));
        assertDoesNotThrow(() -> ApplicationStatus.UNDER_REVIEW.validateTransition(ApplicationStatus.APPROVED));
    }

    @Test
    void rejectsInvalidAndTerminalTransitions() {
        assertFalse(ApplicationStatus.DRAFT.canTransitionTo(ApplicationStatus.APPROVED));
        assertFalse(ApplicationStatus.APPROVED.canTransitionTo(ApplicationStatus.CANCELLED));
        assertFalse(ApplicationStatus.REJECTED.canTransitionTo(ApplicationStatus.UNDER_REVIEW));
        assertFalse(ApplicationStatus.CANCELLED.canTransitionTo(ApplicationStatus.DRAFT));

        assertThrows(InvalidStateTransitionException.class,
                () -> ApplicationStatus.DRAFT.validateTransition(ApplicationStatus.APPROVED));
        assertThrows(InvalidStateTransitionException.class,
                () -> ApplicationStatus.APPROVED.validateTransition(ApplicationStatus.REJECTED));
    }
}
