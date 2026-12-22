package com.admission.common.events;

import java.time.Instant;
import java.util.UUID;

public record ReviewCompletedEvent(
        UUID eventId,
        UUID applicationId,
        UUID applicantId,
        String decision,
        String reason,
        String correlationId,
        Instant occurredAt
) {
}
