package com.weedrice.whiteboard.global.log.scheduler;

import com.weedrice.whiteboard.global.common.util.DateTimeUtils;
import com.weedrice.whiteboard.global.log.config.ErrorLogRetentionProperties;
import com.weedrice.whiteboard.global.log.service.ApiLogCleanupService;
import com.weedrice.whiteboard.global.log.service.ErrorLogCleanupService;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ErrorLogCleanupSchedulerTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 5, 31, 4, 10);
    private static final LocalDateTime CUTOFF = LocalDateTime.of(2026, 2, 28, 4, 10);
    private static final Clock CLOCK = Clock.fixed(NOW.atZone(DateTimeUtils.KST_ZONE_ID).toInstant(),
            DateTimeUtils.KST_ZONE_ID);
    private final ErrorLogCleanupService errors = mock(ErrorLogCleanupService.class);
    private final ApiLogCleanupService api = mock(ApiLogCleanupService.class);
    private final ErrorLogCleanupScheduler scheduler = new ErrorLogCleanupScheduler(
            errors, api, new ErrorLogRetentionProperties(), CLOCK);

    @Test
    void usesThreeCalendarMonthsAndAdvancesEvenWhenAnotherWorkerDeletedTheBatch() {
        when(api.deleteExpiredBatch(CUTOFF, 0, 500)).thenReturn(new ApiLogCleanupService.Batch(620, 500, true));
        when(api.deleteExpiredBatch(CUTOFF, 620, 500)).thenReturn(new ApiLogCleanupService.Batch(1300, 0, true));
        when(api.deleteExpiredBatch(CUTOFF, 1300, 500)).thenReturn(new ApiLogCleanupService.Batch(1310, 5, false));

        scheduler.cleanupExpiredLogs();

        verify(api).deleteExpiredBatch(CUTOFF, 0, 500);
        verify(api).deleteExpiredBatch(CUTOFF, 620, 500);
        verify(api).deleteExpiredBatch(CUTOFF, 1300, 500);
        verifyNoMoreInteractions(api);
        verify(errors).deleteExpiredClientErrors(NOW.minusDays(30), 500);
        verify(errors).deleteExpiredResolvedServerErrors(NOW.minusDays(90), 500);
    }

    @Test
    void errorLogFailureStillRunsApiCleanupAndReportsFailedJob() {
        when(errors.deleteExpiredClientErrors(NOW.minusDays(30), 500)).thenThrow(new IllegalArgumentException());
        when(api.deleteExpiredBatch(CUTOFF, 0, 500)).thenReturn(new ApiLogCleanupService.Batch(0, 0, false));

        assertThatThrownBy(scheduler::cleanupExpiredLogs).isInstanceOf(IllegalStateException.class);

        verify(api).deleteExpiredBatch(CUTOFF, 0, 500);
    }

    @Test
    void apiCleanupFailureStillRunsErrorCleanupAndReportsFailedJob() {
        when(api.deleteExpiredBatch(CUTOFF, 0, 500)).thenThrow(new IllegalArgumentException());

        assertThatThrownBy(scheduler::cleanupExpiredLogs).isInstanceOf(IllegalStateException.class);

        verify(errors).deleteExpiredClientErrors(NOW.minusDays(30), 500);
        verify(errors).deleteExpiredResolvedServerErrors(NOW.minusDays(90), 500);
    }
}
