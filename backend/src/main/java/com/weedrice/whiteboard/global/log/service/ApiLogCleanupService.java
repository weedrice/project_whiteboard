package com.weedrice.whiteboard.global.log.service;

import com.weedrice.whiteboard.global.log.entity.Log;
import com.weedrice.whiteboard.global.log.repository.LogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ApiLogCleanupService {

    // Only rows produced by LogAspect are ordinary API usage records.
    private static final String API_PATTERN = Log.API_LOG_PREFIX + "%";
    private final LogRepository logRepository;

    @Transactional
    public Batch deleteExpiredBatch(LocalDateTime cutoff, long afterId, int batchSize) {
        List<Long> ids = logRepository.findExpiredApiLogIds(cutoff, afterId, API_PATTERN, PageRequest.of(0, batchSize));
        if (ids.isEmpty()) {
            return new Batch(afterId, 0, false);
        }
        int deleted = logRepository.deleteExpiredApiLogs(cutoff, ids, API_PATTERN);
        // A concurrent cleanup can delete some of the same IDs. Advance by the rows read.
        return new Batch(ids.getLast(), deleted, ids.size() == batchSize);
    }

    public record Batch(long lastId, int deleted, boolean hasMore) {
    }
}
