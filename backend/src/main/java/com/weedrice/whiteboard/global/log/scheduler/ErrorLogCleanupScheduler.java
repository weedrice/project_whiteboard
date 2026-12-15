package com.weedrice.whiteboard.global.log.scheduler;

import com.weedrice.whiteboard.global.log.config.ErrorLogRetentionProperties;
import com.weedrice.whiteboard.global.log.service.ApiLogCleanupService;
import com.weedrice.whiteboard.global.log.service.ErrorLogCleanupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

@Slf4j
@Component
@RequiredArgsConstructor
@EnableConfigurationProperties(ErrorLogRetentionProperties.class)
public class ErrorLogCleanupScheduler {

    private static final int API_LOG_RETENTION_MONTHS = 3;
    private static final int API_LOG_BATCH_SIZE = 500;

    private final ErrorLogCleanupService cleanupService;
    private final ApiLogCleanupService apiLogCleanupService;
    private final ErrorLogRetentionProperties properties;
    private final Clock clock;

    @Scheduled(cron = "0 10 4 * * ?", zone = "Asia/Seoul")
    public void cleanupExpiredLogs() {
        LocalDateTime now = LocalDateTime.now(clock);
        boolean errorsCleaned = runCleanup("error", () -> cleanupErrorLogs(now));
        boolean apiCleaned = runCleanup("api", () -> cleanupApiLogs(now.minusMonths(API_LOG_RETENTION_MONTHS)));
        if (!errorsCleaned || !apiCleaned) {
            // Keep the scheduled job's last-success metric accurate even after partial progress.
            throw new IllegalStateException("Log retention cleanup failed");
        }
    }

    private boolean runCleanup(String scope, Runnable cleanup) {
        try {
            cleanup.run();
            return true;
        } catch (RuntimeException exception) {
            log.error("Log retention cleanup failed. scope={}, exceptionType={}", scope,
                    exception.getClass().getSimpleName());
            return false;
        }
    }

    private void cleanupApiLogs(LocalDateTime cutoff) {
        long total = 0;
        long afterId = 0;
        ApiLogCleanupService.Batch batch;
        do {
            batch = apiLogCleanupService.deleteExpiredBatch(cutoff, afterId, API_LOG_BATCH_SIZE);
            afterId = batch.lastId();
            total += batch.deleted();
        } while (batch.hasMore());
        if (total > 0) {
            log.info("Expired API logs deleted. count={}", total);
        }
    }

    private void cleanupErrorLogs(LocalDateTime now) {
        int clientDeleted = deleteClientErrors(now.minusDays(properties.getClientRetentionDays()));
        int serverDeleted = deleteResolvedServerErrors(now.minusDays(properties.getResolvedRetentionDays()));
        if (clientDeleted > 0 || serverDeleted > 0) {
            log.info("Expired error logs deleted. client={}, resolvedServer={}", clientDeleted, serverDeleted);
        }
    }

    private int deleteClientErrors(LocalDateTime cutoff) {
        return deleteAllBatches(() -> cleanupService.deleteExpiredClientErrors(
                cutoff, properties.getCleanupBatchSize()));
    }

    private int deleteResolvedServerErrors(LocalDateTime cutoff) {
        return deleteAllBatches(() -> cleanupService.deleteExpiredResolvedServerErrors(
                cutoff, properties.getCleanupBatchSize()));
    }

    private int deleteAllBatches(BatchDeletion deletion) {
        int total = 0;
        int deleted;
        do {
            deleted = deletion.delete();
            total += deleted;
        } while (deleted == properties.getCleanupBatchSize());
        return total;
    }

    @FunctionalInterface
    private interface BatchDeletion {
        int delete();
    }
}
