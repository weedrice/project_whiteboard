package com.weedrice.whiteboard.global.log.repository;

import com.weedrice.whiteboard.global.config.QuerydslConfig;
import com.weedrice.whiteboard.global.log.entity.Log;
import com.weedrice.whiteboard.global.log.service.ApiLogCleanupService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import({ QuerydslConfig.class, ApiLogCleanupService.class })
class LogRepositoryTest {

    @Autowired private TestEntityManager entityManager;
    @Autowired private ApiLogCleanupService cleanupService;
    @Autowired private LogRepository repository;

    @Test
    void deletesOnlyOlderApiRowsInBoundedIdOrder() {
        LocalDateTime cutoff = LocalDateTime.of(2026, 2, 28, 4, 10);
        String api = "[API LOG] GET /api/v1/posts";
        Long first = persistLog(api, cutoff.minusSeconds(1));
        Long other = persistLog("audit detail mentioning " + api, cutoff.minusYears(1));
        Long boundary = persistLog(api, cutoff);
        Long second = persistLog(api, cutoff.minusDays(2));
        Long recent = persistLog(api, cutoff.plusSeconds(1));
        Long third = persistLog(api, cutoff.minusDays(3));
        Long unclassified = persistLog(null, cutoff.minusYears(1));
        entityManager.clear();

        var full = cleanupService.deleteExpiredBatch(cutoff, 0, 2);

        assertThat(full).isEqualTo(new ApiLogCleanupService.Batch(second, 2, true));
        assertThat(repository.existsById(first)).isFalse();
        assertThat(repository.existsById(second)).isFalse();
        assertThat(repository.existsById(third)).isTrue();

        var tail = cleanupService.deleteExpiredBatch(cutoff, full.lastId(), 2);

        assertThat(tail).isEqualTo(new ApiLogCleanupService.Batch(third, 1, false));
        assertThat(repository.findAll()).extracting(Log::getLogId)
                .containsExactlyInAnyOrder(other, boundary, recent, unclassified);
        assertThat(cleanupService.deleteExpiredBatch(cutoff, 0, 2))
                .isEqualTo(new ApiLogCleanupService.Batch(0, 0, false));
    }

    private Long persistLog(String details, LocalDateTime createdAt) {
        Log log = entityManager.persistAndFlush(Log.builder()
                .ipAddress("127.0.0.1")
                .actionType("list")
                .details(details)
                .build());
        entityManager.getEntityManager()
                .createNativeQuery("UPDATE logs SET created_at = :createdAt WHERE log_id = :id")
                .setParameter("createdAt", createdAt)
                .setParameter("id", log.getLogId())
                .executeUpdate();
        return log.getLogId();
    }
}
