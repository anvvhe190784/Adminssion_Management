package com.admission.notification.dto;

import com.admission.notification.entity.Notification;
import com.admission.notification.entity.NotificationStatus;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        UUID eventId,
        UUID applicantId,
        UUID applicationId,
        String type,
        String message,
        NotificationStatus status,
        String correlationId,
        Instant createdAt
) {

    public static NotificationResponse from(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getEventId(),
                notification.getApplicantId(),
                notification.getApplicationId(),
                notification.getType(),
                notification.getMessage(),
                notification.getStatus(),
                notification.getCorrelationId(),
                notification.getCreatedAt()
        );
    }
}
