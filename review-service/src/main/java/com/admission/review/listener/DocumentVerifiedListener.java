package com.admission.review.listener;

import com.admission.common.constants.HeaderConstants;
import com.admission.common.constants.KafkaTopics;
import com.admission.common.events.DocumentVerifiedEvent;
import com.admission.review.service.ReviewTransactionalWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class DocumentVerifiedListener {

    private static final Logger log = LoggerFactory.getLogger(DocumentVerifiedListener.class);

    private final ReviewTransactionalWriter transactionalWriter;

    public DocumentVerifiedListener(ReviewTransactionalWriter transactionalWriter) {
        this.transactionalWriter = transactionalWriter;
    }

    @KafkaListener(
            topics = KafkaTopics.DOCUMENT_VERIFIED,
            groupId = "${spring.kafka.consumer.group-id:review-service-group}"
    )
    public void onDocumentVerified(DocumentVerifiedEvent event) {
        String correlationId = event.correlationId();
        if (correlationId != null && !correlationId.isBlank()) {
            MDC.put(HeaderConstants.MDC_CORRELATION_ID, correlationId);
        }
        try {
            log.info("Received DocumentVerifiedEvent eventId={} applicationId={} complete={}",
                    event.eventId(), event.applicationId(), event.complete());
            transactionalWriter.processDocumentVerified(event);
        } finally {
            MDC.remove(HeaderConstants.MDC_CORRELATION_ID);
        }
    }
}
