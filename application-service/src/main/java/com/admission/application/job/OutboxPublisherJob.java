package com.admission.application.job;

import com.admission.application.entity.OutboxEvent;
import com.admission.application.repository.OutboxEventRepository;
import com.admission.application.service.ApplicationTransactionalWriter;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Polls unpublished outbox events and publishes them to Kafka outside any open DB transaction.
 */
@Component
public class OutboxPublisherJob {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisherJob.class);
    private static final long KAFKA_SEND_TIMEOUT_SECONDS = 5L;

    private final OutboxEventRepository outboxEventRepository;
    private final ApplicationTransactionalWriter writer;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxPublisherJob(OutboxEventRepository outboxEventRepository,
                              ApplicationTransactionalWriter writer,
                              KafkaTemplate<String, String> kafkaTemplate) {
        this.outboxEventRepository = outboxEventRepository;
        this.writer = writer;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedDelay = 3000)
    @SchedulerLock(name = "outboxPublisherJob", lockAtMostFor = "PT30S", lockAtLeastFor = "PT1S")
    public void publishPendingEvents() {
        List<OutboxEvent> pending = outboxEventRepository.findTop50ByPublishedFalseOrderByCreatedAtAsc();
        for (OutboxEvent event : pending) {
            try {
                kafkaTemplate.send(event.getTopic(), event.getEventKey(), event.getPayload())
                        .get(KAFKA_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                writer.markOutboxPublished(event.getId());
            } catch (Exception ex) {
                log.warn("Failed to publish outbox event id={} topic={}: {}",
                        event.getId(), event.getTopic(), ex.getMessage());
            }
        }
    }
}
