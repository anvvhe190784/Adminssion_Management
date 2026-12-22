package com.admission.common.constants;

public final class KafkaTopics {

    public static final String APPLICATION_SUBMITTED = "admission.application.submitted";
    public static final String APPLICATION_SUBMITTED_DLT = "admission.application.submitted.dlt";

    public static final String DOCUMENT_VERIFIED = "admission.document.verified";
    public static final String DOCUMENT_VERIFIED_DLT = "admission.document.verified.dlt";

    public static final String REVIEW_COMPLETED = "admission.review.completed";
    public static final String REVIEW_COMPLETED_DLT = "admission.review.completed.dlt";

    public static final String NOTIFICATION_REQUESTED = "admission.notification.requested";
    public static final String NOTIFICATION_REQUESTED_DLT = "admission.notification.requested.dlt";

    private KafkaTopics() {
    }
}
