package com.admission.program.repository;

import com.admission.program.entity.Program;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface ProgramRepository extends JpaRepository<Program, UUID> {

    boolean existsByCodeIgnoreCase(String code);

    /**
     * Atomic conditional update preventing quota oversubscription even under concurrent requests.
     */
    @Modifying
    @Query("UPDATE Program p SET p.enrolledCount = p.enrolledCount + 1, p.updatedAt = CURRENT_TIMESTAMP " +
           "WHERE p.id = :id AND p.status = com.admission.program.entity.ProgramStatus.OPEN AND p.enrolledCount < p.quota")
    int tryReserveSeat(@Param("id") UUID id);

    @Modifying
    @Query("UPDATE Program p SET p.enrolledCount = p.enrolledCount - 1, p.updatedAt = CURRENT_TIMESTAMP " +
           "WHERE p.id = :id AND p.enrolledCount > 0")
    int tryReleaseSeat(@Param("id") UUID id);
}
