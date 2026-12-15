package com.weedrice.whiteboard.domain.admin.service;

import com.weedrice.whiteboard.domain.admin.dto.AdminMonitoringResponse;
import com.weedrice.whiteboard.domain.admin.dto.AdminMonitoringResponse.Alert;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AdminMonitoringServiceTest {

    private static final long NOW = 1_800_000_000L;
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final MonitoringPrometheusClient client = mock(MonitoringPrometheusClient.class);
    private final Clock clock = Clock.fixed(Instant.ofEpochSecond(NOW), ZoneOffset.UTC);
    private final AdminMonitoringService service = new AdminMonitoringService(client, clock);

    @Test
    void rejectsNonPresetRangesBeforeAnyQuery() {
        assertThatThrownBy(() -> service.getMonitoring("1h&query=up"))
                .isInstanceOfSatisfying(BusinessException.class,
                        failure -> assertThat(failure.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT_VALUE));
        verifyNoInteractions(client);
    }

    @ParameterizedTest
    @CsvSource({"1h,3600,30", "6h,21600,60", "24h,86400,300", "3d,259200,900", "7d,604800,1800"})
    void preservesZeroNullAndFiniteSamplesWithoutForwardingLabels(String range, int seconds, int step) throws Exception {
        long start = NOW - seconds;
        when(client.range(anyString(), eq(start), eq(NOW), eq(step))).thenAnswer(invocation -> {
            String expression = invocation.getArgument(0);
            var rows = mapper.createArrayNode();
            for (Map<String, String> group : MonitoringQueries.GROUPS) {
                if (!MonitoringQueries.expression(group).equals(expression)) {
                    continue;
                }
                for (String key : group.keySet()) {
                    var row = rows.addObject();
                    row.putObject("metric").put("panel", key).put("instance", "private-value");
                    var values = row.putArray("values");
                    values.addArray().add(start).add("0");
                    values.addArray().add(start + step).add("NaN");
                    values.addArray().add(start + 2L * step).add("+Inf");
                    values.addArray().add(NOW).add("7.5");
                }
            }
            return rows;
        });
        when(client.alerts(start, NOW)).thenReturn(mapper.createArrayNode());

        AdminMonitoringResponse result = service.getMonitoring(range);

        assertThat(result.partial()).isFalse();
        assertThat(result.start()).isEqualTo(start);
        assertThat(result.end()).isEqualTo(NOW);
        assertThat(result.step()).isEqualTo(step);
        assertThat(result.series()).containsKeys("backendUp", "hostCpuPercent", "mcpCallsPerSecond",
                "asyncActive", "heapAfterGcBytes", "httpP95Seconds");
        assertThat(result.series().get("heapUsedBytes"))
                .hasSize(1 + seconds / step).startsWith(0.0, null, null, null).endsWith(7.5);
        assertThat(mapper.writeValueAsString(result)).doesNotContain("private-value", "NaN", "Infinity");
    }

    @Test
    void shortAlertsAreNotLostOnSevenDayChartsAndInstancesAreCoalesced() throws Exception {
        long start = NOW - 604800;
        when(client.range(anyString(), anyLong(), anyLong(), anyInt())).thenReturn(mapper.createArrayNode());
        when(client.range(contains("backendUp"), anyLong(), anyLong(), anyInt())).thenReturn(backendUp());
        when(client.alerts(start, NOW)).thenReturn(mapper.readTree("""
                [
                  {"metric":{"alertname":"NoviIsHeap","severity":"warning","instance":"hidden"},
                   "values":[[1799999820.778,"1"],[1799999850.778,"1"],[1799999990.778,"1"]]},
                  {"metric":{"alertname":"NoviIsHeap","severity":"warning"},
                   "values":[[1799999850.778,"1"],[1799999880.778,"1"]]}
                ]
                """));
        var result = service.getMonitoring("7d");

        assertThat(result.alerts()).containsExactly(
                new Alert("NoviIsHeap", "warning", NOW - 10, null),
                new Alert("NoviIsHeap", "warning", NOW - 180, NOW - 90));
        assertThat(mapper.writeValueAsString(result)).doesNotContain("hidden").contains("\"end\":null");
    }

    @Test
    void isolatesFailedPanelsAndSingleFlightsConcurrentReads() throws Exception {
        when(client.range(anyString(), anyLong(), anyLong(), anyInt())).thenAnswer(invocation -> {
            String expression = invocation.getArgument(0);
            if (expression.contains("backendUp")) {
                return backendUp();
            }
            throw new IOException("private diagnostics");
        });
        when(client.alerts(anyLong(), anyLong())).thenThrow(new IOException("unavailable"));
        try (var pool = Executors.newFixedThreadPool(4)) {
            List<java.util.concurrent.Future<AdminMonitoringResponse>> futures = pool.invokeAll(List.of(
                    () -> service.getMonitoring("1h"), () -> service.getMonitoring("1h"),
                    () -> service.getMonitoring("1h"), () -> service.getMonitoring("1h")));
            var snapshot = futures.getFirst().get();
            assertThat(snapshot.partial()).isTrue();
            assertThat(snapshot.series()).containsOnlyKeys("backendUp");
            assertThat(snapshot.alerts()).isEmpty();
            for (var future : futures) {
                assertThat(future.get()).isSameAs(snapshot);
            }
        }
        verify(client, times(MonitoringQueries.GROUPS.size())).range(anyString(), anyLong(), anyLong(), anyInt());
        verify(client).alerts(NOW - 3600, NOW);
    }

    @Test
    void outageDoesNotProduceAFakeHealthySnapshotOrRepeatFailedQueries() throws Exception {
        when(client.range(anyString(), anyLong(), anyLong(), anyInt())).thenThrow(new IOException("private"));
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> service.getMonitoring("24h"))
                    .isInstanceOfSatisfying(BusinessException.class, failure -> {
                        assertThat(failure.getErrorCode()).isEqualTo(ErrorCode.MONITORING_UNAVAILABLE);
                        assertThat(failure.getMessage()).doesNotContain("private");
                    });
        }
        verify(client, times(MonitoringQueries.GROUPS.size())).range(anyString(), anyLong(), anyLong(), anyInt());
    }

    private JsonNode backendUp() {
        return mapper.readTree("""
                [{"metric":{"panel":"backendUp"},"values":[[1800000000,"1"]]}]
                """);
    }
}
