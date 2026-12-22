package com.admission.common.events;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record DocumentVerifiedEvent(
        UUID eventId,
        UUID applicationId,
        UUID applicantId,
        boolean complete,
        List<String> missingDocuments,
        String correlationId,
        Instant occurredAt
) {
}
