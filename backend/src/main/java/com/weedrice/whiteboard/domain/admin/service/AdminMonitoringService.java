package com.weedrice.whiteboard.domain.admin.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.weedrice.whiteboard.domain.admin.dto.AdminMonitoringResponse;
import com.weedrice.whiteboard.domain.admin.dto.AdminMonitoringResponse.Alert;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AdminMonitoringService {

    private static final Map<String, Window> WINDOWS = Map.of(
            "1h", new Window(3600, 30),
            "6h", new Window(21600, 60),
            "24h", new Window(86400, 300),
            "3d", new Window(259200, 900),
            "7d", new Window(604800, 1800));
    private static final int RULE_INTERVAL = 30;
    private static final Pattern ALERT_NAME = Pattern.compile("NoviIs[A-Za-z0-9_]{1,100}");
    private final MonitoringPrometheusClient prometheus;
    private final Clock clock;
    private final Cache<String, Optional<AdminMonitoringResponse>> snapshots = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(30))
            .maximumSize(WINDOWS.size())
            .build();

    public AdminMonitoringResponse getMonitoring(String range) {
        if (!WINDOWS.containsKey(range)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
        // Atomic per key. A failed scrape is cached as unavailable, never as zero-valued samples.
        return snapshots.get(range, this::load)
                .orElseThrow(() -> new BusinessException(ErrorCode.MONITORING_UNAVAILABLE));
    }

    private Optional<AdminMonitoringResponse> load(String range) {
        Window window = WINDOWS.get(range);
        long end = clock.instant().getEpochSecond();
        long start = end - window.duration();
        long deadline = System.nanoTime() + Duration.ofSeconds(4).toNanos();
        Map<String, List<Double>> series = new HashMap<>();
        List<Alert> alerts = List.of();
        boolean partial = false;
        try {
            for (Map<String, String> group : MonitoringQueries.GROUPS) {
                if (System.nanoTime() - deadline >= 0) {
                    partial = true;
                    break;
                }
                try {
                    JsonNode rows = prometheus.range(MonitoringQueries.expression(group), start, end, window.step());
                    Map<String, List<Double>> values = readGroup(rows, group, start, window);
                    partial |= values.size() < group.size();
                    series.putAll(values);
                } catch (IOException error) {
                    partial = true;
                }
            }
            if (series.isEmpty()) {
                return Optional.empty();
            }
            if (System.nanoTime() - deadline < 0) {
                alerts = readAlerts(prometheus.alerts(start, end), start, end);
            } else {
                partial = true;
            }
        } catch (IOException error) {
            partial = true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
        return Optional.of(new AdminMonitoringResponse(range, start, end, window.step(), partial,
                Map.copyOf(series), alerts));
    }

    private Map<String, List<Double>> readGroup(JsonNode rows, Map<String, String> group, long start,
                                                 Window window) throws IOException {
        Map<String, List<Double>> result = new HashMap<>();
        for (JsonNode row : rows) {
            String key = row.path("metric").path("panel").asString("");
            if (!group.containsKey(key) || result.containsKey(key) || !row.path("values").isArray()) {
                throw new IOException("Invalid monitoring series");
            }
            List<Double> samples = new ArrayList<>(Collections.nCopies(window.duration() / window.step() + 1, null));
            for (JsonNode pair : row.path("values")) {
                long offset = pair.path(0).asLong(-1) - start;
                if (offset < 0 || offset > window.duration() || offset % window.step() != 0) {
                    throw new IOException("Invalid monitoring timestamp");
                }
                double value = pair.path(1).asDouble(Double.NaN);
                if (Double.isFinite(value)) {
                    samples.set((int) (offset / window.step()), value);
                }
            }
            result.put(key, Collections.unmodifiableList(samples));
        }
        return result;
    }

    private List<Alert> readAlerts(JsonNode rows, long start, long end) throws IOException {
        // Coalesce overlapping instances by rule. Discard instance, IP, job and all other source labels.
        Map<Rule, TreeSet<Long>> samples = new HashMap<>();
        for (JsonNode row : rows) {
            String name = row.path("metric").path("alertname").asString("");
            String severity = row.path("metric").path("severity").asString("");
            if (!ALERT_NAME.matcher(name).matches() || !row.path("values").isArray()) {
                throw new IOException("Invalid monitoring alert");
            }
            String level = switch (severity) {
                case "critical", "warning", "info" -> severity;
                default -> "unknown";
            };
            TreeSet<Long> points = samples.computeIfAbsent(new Rule(name, level), ignored -> new TreeSet<>());
            for (JsonNode pair : row.path("values")) {
                long time = pair.path(0).asLong(-1);
                if (time >= start && time <= end && pair.path(1).asDouble(0) == 1) {
                    points.add(time);
                }
            }
        }
        List<Alert> alerts = new ArrayList<>();
        samples.forEach((rule, points) -> {
            long first = -1;
            long last = -1;
            for (long time : points) {
                if (last >= 0 && time - last > RULE_INTERVAL) {
                    alerts.add(new Alert(rule.name(), rule.severity(), first, last + RULE_INTERVAL));
                    first = -1;
                }
                if (first < 0) {
                    first = time;
                }
                last = time;
            }
            if (last >= 0) {
                alerts.add(new Alert(rule.name(), rule.severity(), first,
                        last + RULE_INTERVAL >= end ? null : last + RULE_INTERVAL));
            }
        });
        return alerts.stream().sorted(Comparator.comparingLong(Alert::start).reversed().thenComparing(Alert::name))
                .toList();
    }

    private record Window(int duration, int step) {}

    private record Rule(String name, String severity) {}
}
