package com.admission.common.events;

import java.time.Instant;
import java.util.UUID;

public record NotificationRequestedEvent(
        UUID eventId,
        UUID applicantId,
        UUID applicationId,
        String type,
        String message,
        String correlationId,
        Instant occurredAt
) {
}
