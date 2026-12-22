package com.admission.application.repository;

import com.admission.application.domain.ApplicationStatus;
import com.admission.application.entity.AdmissionApplication;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AdmissionApplicationRepository extends JpaRepository<AdmissionApplication, UUID> {

    Optional<AdmissionApplication> findByIdempotencyKey(String idempotencyKey);

    Page<AdmissionApplication> findByApplicantId(UUID applicantId, Pageable pageable);

    List<AdmissionApplication> findByStatusInAndUpdatedAtBefore(Collection<ApplicationStatus> statuses, Instant cutoff);
}
