package com.admission.applicant.service;

import com.admission.applicant.dto.ApplicantResponse;
import com.admission.applicant.dto.UpdateProfileRequest;
import com.admission.applicant.entity.Applicant;
import com.admission.applicant.repository.ApplicantRepository;
import com.admission.common.exception.ResourceNotFoundException;
import com.admission.common.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ApplicantService {

    private final ApplicantRepository applicantRepository;

    public ApplicantService(ApplicantRepository applicantRepository) {
        this.applicantRepository = applicantRepository;
    }

    @Transactional(readOnly = true)
    public ApplicantResponse getProfile(UUID applicantId, CurrentUser currentUser) {
        // Strict BOLA/IDOR ownership check
        currentUser.requireOwnerOrStaff(applicantId);
        Applicant applicant = applicantRepository.findById(applicantId)
                .orElseThrow(() -> new ResourceNotFoundException("Applicant not found"));
        return ApplicantResponse.from(applicant);
    }

    @Transactional
    public ApplicantResponse updateOwnProfile(CurrentUser currentUser, UpdateProfileRequest req) {
        Applicant applicant = applicantRepository.findById(currentUser.userId())
                .orElseThrow(() -> new ResourceNotFoundException("Applicant not found"));
        applicant.updateProfile(req.fullName().trim(), req.phone());
        return ApplicantResponse.from(applicant);
    }
}
