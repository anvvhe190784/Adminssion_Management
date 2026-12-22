package com.admission.applicant.controller;

import com.admission.applicant.dto.ApplicantResponse;
import com.admission.applicant.dto.UpdateProfileRequest;
import com.admission.applicant.service.ApplicantService;
import com.admission.common.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/applicants")
public class ApplicantController {

    private final ApplicantService applicantService;

    public ApplicantController(ApplicantService applicantService) {
        this.applicantService = applicantService;
    }

    @GetMapping("/me")
    public ResponseEntity<ApplicantResponse> getMe(@AuthenticationPrincipal CurrentUser currentUser) {
        return ResponseEntity.ok(applicantService.getProfile(currentUser.userId(), currentUser));
    }

    @PutMapping("/me")
    public ResponseEntity<ApplicantResponse> updateMe(@AuthenticationPrincipal CurrentUser currentUser,
                                                      @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(applicantService.updateOwnProfile(currentUser, request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApplicantResponse> getById(@PathVariable UUID id,
                                                     @AuthenticationPrincipal CurrentUser currentUser) {
        return ResponseEntity.ok(applicantService.getProfile(id, currentUser));
    }
}
