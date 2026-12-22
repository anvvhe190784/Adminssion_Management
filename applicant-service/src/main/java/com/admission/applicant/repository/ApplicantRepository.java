package com.admission.applicant.repository;

import com.admission.applicant.entity.Applicant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ApplicantRepository extends JpaRepository<Applicant, UUID> {
    Optional<Applicant> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
}
