package com.admission.review.job;

import com.admission.common.constants.KafkaTopics;
import com.admission.common.events.NotificationRequestedEvent;
import com.admission.common.events.ReviewCompletedEvent;
import com.admission.review.domain.OutboxEvent;
import com.admission.review.repository.OutboxEventRepository;
import com.admission.review.service.ReviewTransactionalWriter;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
public class OutboxPublisherJob {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisherJob.class);
    private static final long SEND_TIMEOUT_SECONDS = 5L;

    private final OutboxEventRepository outboxEventRepository;
    private final ReviewTransactionalWriter transactionalWriter;
    private final KafkaTemplate<Object, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public OutboxPublisherJob(OutboxEventRepository outboxEventRepository,
                              ReviewTransactionalWriter transactionalWriter,
                              KafkaTemplate<Object, Object> kafkaTemplate,
                              ObjectMapper objectMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.transactionalWriter = transactionalWriter;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelay = 3000)
    @SchedulerLock(name = "reviewOutboxPublisher", lockAtMostFor = "PT2M", lockAtLeastFor = "PT1S")
    public void publishPendingEvents() {
        List<OutboxEvent> pending = outboxEventRepository.findTop50ByPublishedFalseOrderByCreatedAtAsc();
        for (OutboxEvent event : pending) {
            try {
                kafkaTemplate.send(event.getTopic(), event.getEventKey(), event.getPayload())
                        .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                transactionalWriter.markOutboxPublished(event.getId());
                log.info("Published outbox event id={} topic={} key={}",
                        event.getId(), event.getTopic(), event.getEventKey());
            } catch (Exception ex) {
                log.error("Failed to publish outbox event id={} topic={}",
                        event.getId(), event.getTopic(), ex);
                transactionalWriter.incrementOutboxRetry(event.getId());
                if (ex instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private Object deserializePayload(OutboxEvent event) throws Exception {
        return switch (event.getTopic()) {
            case KafkaTopics.REVIEW_COMPLETED ->
                    objectMapper.readValue(event.getPayload(), ReviewCompletedEvent.class);
            case KafkaTopics.NOTIFICATION_REQUESTED ->
                    objectMapper.readValue(event.getPayload(), NotificationRequestedEvent.class);
            default -> event.getPayload();
        };
    }
}
