package com.admission.applicant.repository;

import com.admission.applicant.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    @Query("SELECT rt FROM RefreshToken rt JOIN FETCH rt.applicant WHERE rt.tokenJti = :jti")
    Optional<RefreshToken> findByTokenJtiWithApplicant(@Param("jti") String jti);

    Optional<RefreshToken> findByTokenJti(String jti);
}
