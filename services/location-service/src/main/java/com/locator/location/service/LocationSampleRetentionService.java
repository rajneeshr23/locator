package com.locator.location.service;

import com.locator.location.repository.LocationSampleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Deletes expired location_samples rows in bounded batches to enforce partner data retention limits.
 */
@Service
public class LocationSampleRetentionService {

    private static final Logger log = LoggerFactory.getLogger(LocationSampleRetentionService.class);

    private final LocationSampleRepository repository;
    private final boolean enabled;
    private final int retentionDays;
    private final int batchSize;
    private final int maxBatchesPerRun;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public LocationSampleRetentionService(
            LocationSampleRepository repository,
            @Value("${location.retention.enabled:true}") boolean enabled,
            @Value("${location.retention.days:${locator.location.retention-days:30}}") int retentionDays,
            @Value("${location.retention.batch-size:500}") int batchSize,
            @Value("${location.retention.max-batches-per-run:20}") int maxBatchesPerRun
    ) {
        this(repository, enabled, retentionDays, batchSize, maxBatchesPerRun, Clock.systemUTC());
    }

    public LocationSampleRetentionService(
            LocationSampleRepository repository,
            boolean enabled,
            int retentionDays,
            int batchSize,
            int maxBatchesPerRun,
            Clock clock
    ) {
        this.repository = repository;
        this.enabled = enabled;
        this.retentionDays = Math.max(1, retentionDays);
        this.batchSize = Math.max(1, batchSize);
        this.maxBatchesPerRun = Math.max(1, maxBatchesPerRun);
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${location.retention.interval-ms:3600000}")
    @Transactional
    public int scheduledPurge() {
        if (!enabled) {
            return 0;
        }
        return purgeExpiredSamplesNow();
    }

    @Transactional
    public int purgeExpiredSamplesNow() {
        Instant cutoff = clock.instant().minus(retentionDays, ChronoUnit.DAYS);
        int totalDeleted = 0;
        for (int batch = 0; batch < maxBatchesPerRun; batch++) {
            int deleted = repository.deleteExpiredBatch(cutoff, batchSize);
            totalDeleted += deleted;
            if (deleted < batchSize) {
                break;
            }
        }
        if (totalDeleted > 0) {
            log.info("Purged {} expired location_samples older than {} days (cutoff={})",
                    totalDeleted, retentionDays, cutoff);
        }
        return totalDeleted;
    }
}
