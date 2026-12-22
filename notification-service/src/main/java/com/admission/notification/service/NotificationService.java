package com.admission.notification.service;

import com.admission.common.constants.KafkaTopics;
import com.admission.common.events.NotificationRequestedEvent;
import com.admission.common.exception.ForbiddenAccessException;
import com.admission.common.security.CurrentUser;
import com.admission.notification.dto.NotificationResponse;
import com.admission.notification.entity.Notification;
import com.admission.notification.entity.NotificationStatus;
import com.admission.notification.entity.ProcessedEvent;
import com.admission.notification.repository.NotificationRepository;
import com.admission.notification.repository.ProcessedEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    public static final int MAX_PAGE_SIZE = 50;

    private final NotificationRepository notificationRepository;
    private final ProcessedEventRepository processedEventRepository;

    public NotificationService(NotificationRepository notificationRepository,
                               ProcessedEventRepository processedEventRepository) {
        this.notificationRepository = notificationRepository;
        this.processedEventRepository = processedEventRepository;
    }

    @Transactional
    public void recordNotification(NotificationRequestedEvent event) {
        if (event == null || event.eventId() == null) {
            throw new IllegalArgumentException("NotificationRequestedEvent and eventId must not be null");
        }
        if (processedEventRepository.existsById(event.eventId())
                || notificationRepository.existsByEventId(event.eventId())) {
            log.info("Skipping duplicate notification event eventId={} applicationId={} type={}",
                    event.eventId(), event.applicationId(), event.type());
            return;
        }

        processedEventRepository.save(new ProcessedEvent(event.eventId(), KafkaTopics.NOTIFICATION_REQUESTED));
        Notification notification = new Notification(
                UUID.randomUUID(),
                event.eventId(),
                event.applicantId(),
                event.applicationId(),
                event.type(),
                event.message(),
                NotificationStatus.SENT,
                event.correlationId(),
                event.occurredAt() != null ? event.occurredAt() : Instant.now()
        );
        notificationRepository.save(notification);
        log.info("Recorded notification eventId={} applicationId={} type={} status=SENT",
                event.eventId(), event.applicationId(), event.type());
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> getForApplicant(UUID applicantId, CurrentUser user, int page, int size) {
        if (user == null) {
            throw new ForbiddenAccessException("Authentication required to access notifications");
        }
        user.requireOwnerOrStaff(applicantId);

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        return notificationRepository
                .findByApplicantIdOrderByCreatedAtDesc(applicantId, PageRequest.of(safePage, safeSize))
                .map(NotificationResponse::from);
    }
}
