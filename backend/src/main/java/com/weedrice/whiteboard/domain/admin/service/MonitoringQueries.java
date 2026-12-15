package com.weedrice.whiteboard.domain.admin.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** One scalar per panel and timestamp. Only these server-owned expressions are sent to Prometheus. */
final class MonitoringQueries {

    private static final String APP = "{job=\"noviis-backend\"}";
    private static final String HOST = "{job=\"noviis-host\"}";
    private static final String MCP = "{job=\"noviis-mcp\"}";
    private static final String HEAP = "{job=\"noviis-backend\",area=\"heap\"}";

    // Group related panels to keep one failed query from hiding all the other sections.
    static final List<Map<String, String>> GROUPS = List.of(
            Map.of(
                    "backendUp", "up" + APP,
                    "hostUp", "up" + HOST,
                    "mcpUp", "up" + MCP,
                    "prometheusUp", "up{job=\"prometheus\"}",
                    "hostCpuPercent", "100 * (1 - avg(rate(node_cpu_seconds_total{job=\"noviis-host\",mode=\"idle\"}[5m])))",
                    "memTotalBytes", "node_memory_MemTotal_bytes" + HOST,
                    "memAvailableBytes", "node_memory_MemAvailable_bytes" + HOST,
                    "swapUsedBytes", "node_memory_SwapTotal_bytes" + HOST + " - node_memory_SwapFree_bytes" + HOST),
            Map.of(
                    "heapUsedBytes", "sum(jvm_memory_used_bytes" + HEAP + ")",
                    "heapMaxBytes", "sum(jvm_memory_max_bytes" + HEAP + " > 0)",
                    "heapAfterGcBytes", "sum(jvm_memory_used_after_last_gc_bytes" + HEAP + ")",
                    "gcPausePercent", "100 * sum(rate(jvm_gc_pause_seconds_sum" + APP + "[5m]))",
                    "processCpuPercent", "100 * process_cpu_usage" + APP,
                    "threads", "jvm_threads_live_threads" + APP),
            Map.of(
                    "dbActive", "sum(hikaricp_connections_active" + APP + ")",
                    "dbMax", "sum(hikaricp_connections_max" + APP + ")",
                    "sseActive", "noviis_sse_connections_active" + APP,
                    "asyncQueued", "sum(noviis_async_queue_depth" + APP + ")",
                    "asyncActive", "sum(noviis_async_active" + APP + ")",
                    "feedPending", "noviis_feed_generation_jobs_pending" + APP,
                    "notificationPending", "noviis_notification_delivery_jobs_pending" + APP,
                    "semanticPending", "noviis_semantic_jobs_pending" + APP),
            // Do not fan out across thousands of HTTP buckets on each dashboard request.
            Map.of(
                    "httpRps", "noviis:http_rps:rate5m",
                    "httpP95Seconds", "noviis:http_p95_seconds:rate5m",
                    "httpP99Seconds", "noviis:http_p99_seconds:rate5m",
                    "http5xxRps", "noviis:http_5xx_rps:rate5m"),
            Map.of(
                    "mcpRssBytes", "process_resident_memory_bytes" + MCP,
                    "mcpCpuPercent", "100 * rate(process_cpu_seconds_total" + MCP + "[5m])",
                    "mcpCallsPerSecond", "noviis:mcp_tool_rps:rate5m",
                    "mcpErrorsPerSecond", "noviis:mcp_tool_errors_rps:rate5m",
                    "mcpInFlight", "noviis_mcp_requests_in_flight" + MCP,
                    "mcpP95Seconds", "noviis:mcp_tool_p95_seconds:rate5m"));

    private MonitoringQueries() {}

    static String expression(Map<String, String> group) {
        return group.entrySet().stream()
                .map(entry -> "label_replace((" + entry.getValue() + "),\"panel\",\"" + entry.getKey()
                        + "\",\"__name__\",\".*\")")
                .collect(Collectors.joining(" or "));
    }
}
