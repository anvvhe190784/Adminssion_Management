package com.admission.document.controller;

import com.admission.common.security.CurrentUser;
import com.admission.document.dto.DocumentChecklistResponse;
import com.admission.document.dto.VerifyDocumentsRequest;
import com.admission.document.service.DocumentService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @GetMapping("/application/{applicationId}")
    public List<DocumentChecklistResponse> getByApplicationId(
            @PathVariable UUID applicationId,
            @AuthenticationPrincipal CurrentUser currentUser) {
        return documentService.getByApplicationId(applicationId, currentUser);
    }

    @PostMapping("/application/{applicationId}/verify")
    @PreAuthorize("hasAnyRole('ADMIN','REVIEWER')")
    public List<DocumentChecklistResponse> verifyDocuments(
            @PathVariable UUID applicationId,
            @Valid @RequestBody VerifyDocumentsRequest request) {
        return documentService.verifyDocuments(applicationId, request);
    }
}
