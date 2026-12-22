package com.admission.notification;

import com.admission.common.events.NotificationRequestedEvent;
import com.admission.notification.entity.Notification;
import com.admission.notification.entity.NotificationStatus;
import com.admission.notification.repository.NotificationRepository;
import com.admission.notification.repository.ProcessedEventRepository;
import com.admission.notification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "spring.kafka.listener.auto-startup=false",
        "spring.task.scheduling.enabled=false"
})
@Testcontainers(disabledWithoutDocker = true)
class NotificationRepositoryIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @MockitoBean
    private KafkaTemplate<Object, Object> kafkaTemplate;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @BeforeEach
    void cleanDatabase() {
        notificationRepository.deleteAll();
        processedEventRepository.deleteAll();
    }

    @Test
    void recordNotificationTwiceWithSameEventIsIdempotent() {
        UUID eventId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        UUID applicationId = UUID.randomUUID();
        NotificationRequestedEvent event = new NotificationRequestedEvent(
                eventId,
                applicantId,
                applicationId,
                "ADMISSION_RESULT",
                "Your admission application has been APPROVED.",
                "corr-notif-1",
                Instant.now()
        );

        notificationService.recordNotification(event);
        notificationService.recordNotification(event);

        assertThat(processedEventRepository.existsById(eventId)).isTrue();

        List<Notification> notifications = notificationRepository.findAll();
        assertThat(notifications).hasSize(1);
        Notification saved = notifications.getFirst();
        assertThat(saved.getEventId()).isEqualTo(eventId);
        assertThat(saved.getApplicantId()).isEqualTo(applicantId);
        assertThat(saved.getApplicationId()).isEqualTo(applicationId);
        assertThat(saved.getType()).isEqualTo("ADMISSION_RESULT");
        assertThat(saved.getMessage()).isEqualTo("Your admission application has been APPROVED.");
        assertThat(saved.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(saved.getCorrelationId()).isEqualTo("corr-notif-1");
    }
}
