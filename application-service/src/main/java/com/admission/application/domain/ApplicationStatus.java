package com.admission.application.domain;

import com.admission.common.exception.InvalidStateTransitionException;

import java.util.EnumSet;
import java.util.Set;

public enum ApplicationStatus {
    DRAFT,
    SUBMITTED,
    DOCUMENT_CHECKING,
    UNDER_REVIEW,
    APPROVED,
    REJECTED,
    CANCELLED;

    public Set<ApplicationStatus> allowedTransitions() {
        return switch (this) {
            case DRAFT -> EnumSet.of(SUBMITTED, CANCELLED);
            case SUBMITTED -> EnumSet.of(DOCUMENT_CHECKING, CANCELLED);
            case DOCUMENT_CHECKING -> EnumSet.of(UNDER_REVIEW, REJECTED, CANCELLED);
            case UNDER_REVIEW -> EnumSet.of(APPROVED, REJECTED, CANCELLED);
            case APPROVED, REJECTED, CANCELLED -> EnumSet.noneOf(ApplicationStatus.class);
        };
    }

    public boolean canTransitionTo(ApplicationStatus target) {
        return target != null && allowedTransitions().contains(target);
    }

    public void validateTransition(ApplicationStatus target) {
        if (!canTransitionTo(target)) {
            throw new InvalidStateTransitionException(
                    "Cannot transition application status from " + this + " to " + target
            );
        }
    }
}
