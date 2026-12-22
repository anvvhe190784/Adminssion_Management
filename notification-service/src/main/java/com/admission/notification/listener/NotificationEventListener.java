package com.admission.notification.listener;

import com.admission.common.constants.HeaderConstants;
import com.admission.common.constants.KafkaTopics;
import com.admission.common.events.NotificationRequestedEvent;
import com.admission.notification.service.NotificationService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class NotificationEventListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventListener.class);

    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;

    public NotificationEventListener(NotificationService notificationService, ObjectMapper objectMapper) {
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = KafkaTopics.NOTIFICATION_REQUESTED, groupId = "notification-service-group")
    public void onNotificationRequested(String payload) {
        NotificationRequestedEvent event = deserialize(payload);
        String previousCorrelationId = MDC.get(HeaderConstants.MDC_CORRELATION_ID);
        try {
            if (event.correlationId() != null && !event.correlationId().isBlank()) {
                MDC.put(HeaderConstants.MDC_CORRELATION_ID, event.correlationId());
            }
            log.info("Processing notification event eventId={} applicationId={} type={}",
                    event.eventId(), event.applicationId(), event.type());
            notificationService.recordNotification(event);
        } finally {
            if (previousCorrelationId != null) {
                MDC.put(HeaderConstants.MDC_CORRELATION_ID, previousCorrelationId);
            } else {
                MDC.remove(HeaderConstants.MDC_CORRELATION_ID);
            }
        }
    }

    private NotificationRequestedEvent deserialize(String payload) {
        try {
            return objectMapper.readValue(payload, NotificationRequestedEvent.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Failed to deserialize NotificationRequestedEvent payload", ex);
        }
    }
}
