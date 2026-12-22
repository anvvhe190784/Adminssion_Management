package com.admission.document.listener;

import com.admission.common.constants.HeaderConstants;
import com.admission.common.constants.KafkaTopics;
import com.admission.common.events.ApplicationSubmittedEvent;
import com.admission.document.service.DocumentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class ApplicationSubmittedListener {

    private static final Logger log = LoggerFactory.getLogger(ApplicationSubmittedListener.class);

    private final DocumentService documentService;

    public ApplicationSubmittedListener(DocumentService documentService) {
        this.documentService = documentService;
    }

    @KafkaListener(
            topics = KafkaTopics.APPLICATION_SUBMITTED,
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void onApplicationSubmitted(ApplicationSubmittedEvent event) {
        if (event.correlationId() != null && !event.correlationId().isBlank()) {
            MDC.put(HeaderConstants.MDC_CORRELATION_ID, event.correlationId());
        }
        try {
            log.info("Received ApplicationSubmittedEvent eventId={} applicationId={}",
                    event.eventId(), event.applicationId());
            documentService.handleApplicationSubmitted(event);
        } finally {
            MDC.remove(HeaderConstants.MDC_CORRELATION_ID);
        }
    }
}
