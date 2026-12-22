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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private ProcessedEventRepository processedEventRepository;

    @InjectMocks
    private NotificationService notificationService;

    @Test
    void recordNotification_duplicateEvent_isSkipped() {
        UUID eventId = UUID.randomUUID();
        NotificationRequestedEvent event = new NotificationRequestedEvent(
                eventId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "MISSING_DOCUMENTS",
                "Please upload transcript",
                "corr-123",
                Instant.now()
        );

        when(processedEventRepository.existsById(eventId)).thenReturn(true);

        notificationService.recordNotification(event);

        verify(processedEventRepository, never()).save(any(ProcessedEvent.class));
        verify(notificationRepository, never()).save(any(Notification.class));
    }

    @Test
    void recordNotification_validEvent_persistsNotificationAndProcessedEvent() {
        UUID eventId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        UUID applicationId = UUID.randomUUID();
        Instant occurredAt = Instant.now();

        NotificationRequestedEvent event = new NotificationRequestedEvent(
                eventId,
                applicantId,
                applicationId,
                "ADMISSION_RESULT",
                "Your application has been approved",
                "corr-456",
                occurredAt
        );

        when(processedEventRepository.existsById(eventId)).thenReturn(false);
        when(notificationRepository.existsByEventId(eventId)).thenReturn(false);

        notificationService.recordNotification(event);

        ArgumentCaptor<ProcessedEvent> processedCaptor = ArgumentCaptor.forClass(ProcessedEvent.class);
        verify(processedEventRepository).save(processedCaptor.capture());
        assertThat(processedCaptor.getValue().getEventId()).isEqualTo(eventId);
        assertThat(processedCaptor.getValue().getTopic()).isEqualTo(KafkaTopics.NOTIFICATION_REQUESTED);

        ArgumentCaptor<Notification> notificationCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(notificationCaptor.capture());
        Notification saved = notificationCaptor.getValue();
        assertThat(saved.getEventId()).isEqualTo(eventId);
        assertThat(saved.getApplicantId()).isEqualTo(applicantId);
        assertThat(saved.getApplicationId()).isEqualTo(applicationId);
        assertThat(saved.getType()).isEqualTo("ADMISSION_RESULT");
        assertThat(saved.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(saved.getCorrelationId()).isEqualTo("corr-456");
    }

    @Test
    void getForApplicant_otherApplicant_throwsForbiddenAccessException() {
        UUID targetApplicantId = UUID.randomUUID();
        CurrentUser caller = new CurrentUser(UUID.randomUUID(), "other@example.com", Set.of("APPLICANT"));

        assertThatThrownBy(() -> notificationService.getForApplicant(targetApplicantId, caller, 0, 20))
                .isInstanceOf(ForbiddenAccessException.class);

        verify(notificationRepository, never()).findByApplicantIdOrderByCreatedAtDesc(any(), any());
    }

    @Test
    void getForApplicant_sizeExceedsMax_isCappedAt50() {
        UUID applicantId = UUID.randomUUID();
        CurrentUser caller = new CurrentUser(applicantId, "applicant@example.com", Set.of("APPLICANT"));
        Notification notification = new Notification(
                UUID.randomUUID(),
                UUID.randomUUID(),
                applicantId,
                UUID.randomUUID(),
                "MISSING_DOCUMENTS",
                "Upload ID card",
                NotificationStatus.SENT,
                "corr-789",
                Instant.now()
        );
        when(notificationRepository.findByApplicantIdOrderByCreatedAtDesc(eq(applicantId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(notification)));

        Page<NotificationResponse> result = notificationService.getForApplicant(applicantId, caller, -1, 200);

        assertThat(result.getContent()).hasSize(1);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificationRepository).findByApplicantIdOrderByCreatedAtDesc(eq(applicantId), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageNumber()).isZero();
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(50);
    }
}
