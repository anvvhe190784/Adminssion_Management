package com.admission.application.job;

import com.admission.application.domain.ApplicationStatus;
import com.admission.application.entity.AdmissionApplication;
import com.admission.application.repository.AdmissionApplicationRepository;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Detects applications stuck in intermediate processing states for operational alerting and recovery.
 */
@Component
public class StuckApplicationCleanerJob {

    private static final Logger log = LoggerFactory.getLogger(StuckApplicationCleanerJob.class);
    private static final Duration STUCK_THRESHOLD = Duration.ofHours(2);
    private static final Set<ApplicationStatus> INTERMEDIATE_STATUSES = Set.of(
            ApplicationStatus.SUBMITTED,
            ApplicationStatus.DOCUMENT_CHECKING
    );

    private final AdmissionApplicationRepository applicationRepository;

    public StuckApplicationCleanerJob(AdmissionApplicationRepository applicationRepository) {
        this.applicationRepository = applicationRepository;
    }

    @Scheduled(cron = "0 */15 * * * *")
    @SchedulerLock(name = "stuckApplicationCleanerJob", lockAtMostFor = "PT2M", lockAtLeastFor = "PT10S")
    public void detectStuckApplications() {
        Instant cutoff = Instant.now().minus(STUCK_THRESHOLD);
        List<AdmissionApplication> stuck = applicationRepository.findByStatusInAndUpdatedAtBefore(
                INTERMEDIATE_STATUSES,
                cutoff
        );
        if (!stuck.isEmpty()) {
            log.warn("Detected {} applications stuck in intermediate states before {}", stuck.size(), cutoff);
            for (AdmissionApplication app : stuck) {
                log.warn("Stuck application id={} status={} updatedAt={}",
                        app.getId(), app.getStatus(), app.getUpdatedAt());
            }
        }
    }
}
