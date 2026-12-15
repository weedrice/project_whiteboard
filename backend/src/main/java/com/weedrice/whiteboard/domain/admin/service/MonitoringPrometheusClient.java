package com.weedrice.whiteboard.domain.admin.service;

import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Component
class MonitoringPrometheusClient {

    private static final String API = "http://127.0.0.1:9090/api/v1/";
    private static final int RESPONSE_LIMIT = 2 * 1024 * 1024;
    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(500))
            .proxy(HttpClient.Builder.NO_PROXY)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    MonitoringPrometheusClient(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    JsonNode range(String expression, long start, long end, int step) throws IOException, InterruptedException {
        return matrix("query_range", expression, "&start=" + start + "&end=" + end + "&step=" + step);
    }

    JsonNode alerts(long start, long end) throws IOException, InterruptedException {
        // A range selector preserves 30s rule samples even when charts are downsampled to 30min.
        String expression = "ALERTS{alertname=~\"NoviIs.*\",alertstate=\"firing\"}[" + (end - start) + "s]";
        return matrix("query", expression, "&time=" + end);
    }

    private JsonNode matrix(String path, String expression, String period) throws IOException, InterruptedException {
        String form = "query=" + URLEncoder.encode(expression, StandardCharsets.UTF_8) + period + "&timeout=1s";
        HttpRequest request = HttpRequest.newBuilder(URI.create(API + path))
                .timeout(Duration.ofMillis(1500))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        HttpResponse<byte[]> response = http.send(request,
                HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofByteArray(), RESPONSE_LIMIT));
        if (response.statusCode() != 200) {
            throw new IOException("Monitoring query unavailable");
        }
        try {
            JsonNode body = mapper.readTree(response.body());
            JsonNode data = body.path("data");
            if ("success".equals(body.path("status").asString(""))
                    && "matrix".equals(data.path("resultType").asString(""))
                    && data.path("result").isArray() && body.path("warnings").isMissingNode()) {
                return data.path("result");
            }
        } catch (JacksonException ignored) {
            // Never forward an upstream error, labels or raw response to application error logs.
        }
        throw new IOException("Invalid monitoring response");
    }
}
