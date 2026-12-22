package com.admission.document.service;

import com.admission.common.events.ApplicationSubmittedEvent;
import com.admission.common.exception.ResourceNotFoundException;
import com.admission.common.security.CurrentUser;
import com.admission.document.dto.DocumentChecklistResponse;
import com.admission.document.dto.VerifyDocumentsRequest;
import com.admission.document.entity.DocumentChecklist;
import com.admission.document.repository.DocumentChecklistRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    private final DocumentChecklistRepository checklistRepository;
    private final DocumentTransactionalWriter writer;

    public DocumentService(DocumentChecklistRepository checklistRepository,
                           DocumentTransactionalWriter writer) {
        this.checklistRepository = checklistRepository;
        this.writer = writer;
    }

    public boolean handleApplicationSubmitted(ApplicationSubmittedEvent event) {
        boolean created = writer.createChecklistIfNotProcessed(event);
        if (!created) {
            log.info("Skipping duplicate ApplicationSubmittedEvent eventId={} applicationId={}",
                    event.eventId(), event.applicationId());
            return false;
        }
        log.info("Created document checklist for applicationId={}", event.applicationId());
        return true;
    }

    @Transactional(readOnly = true)
    public List<DocumentChecklistResponse> getByApplicationId(UUID applicationId, CurrentUser user) {
        List<DocumentChecklist> items = checklistRepository.findByApplicationIdOrderByDocumentTypeAsc(applicationId);
        if (items.isEmpty()) {
            throw new ResourceNotFoundException("Document checklist not found for application: " + applicationId);
        }
        user.requireOwnerOrStaff(items.getFirst().getApplicantId());
        return items.stream()
                .map(DocumentChecklistResponse::from)
                .toList();
    }

    public List<DocumentChecklistResponse> verifyDocuments(UUID applicationId, VerifyDocumentsRequest request) {
        return writer.verifyDocumentsWithOutbox(applicationId, request).stream()
                .map(DocumentChecklistResponse::from)
                .toList();
    }
}
