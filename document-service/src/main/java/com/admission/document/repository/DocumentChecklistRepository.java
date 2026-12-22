package com.admission.document.repository;

import com.admission.document.entity.DocumentChecklist;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DocumentChecklistRepository extends JpaRepository<DocumentChecklist, UUID> {

    List<DocumentChecklist> findByApplicationIdOrderByDocumentTypeAsc(UUID applicationId);
}
