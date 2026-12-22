package com.admission.review.repository;

import com.admission.review.domain.ApplicationReview;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ApplicationReviewRepository extends JpaRepository<ApplicationReview, UUID> {

    Optional<ApplicationReview> findByApplicationId(UUID applicationId);

    boolean existsByApplicationId(UUID applicationId);
}
