package com.admission.common.events;

import java.time.Instant;
import java.util.UUID;

public record ApplicationSubmittedEvent(
        UUID eventId,
        UUID applicationId,
        UUID applicantId,
        UUID programId,
        String correlationId,
        Instant occurredAt
) {
}
