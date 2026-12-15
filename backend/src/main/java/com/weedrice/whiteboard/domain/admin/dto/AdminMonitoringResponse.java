package com.weedrice.whiteboard.domain.admin.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

/** All timestamps and the sample interval are in seconds. */
public record AdminMonitoringResponse(
        String range,
        long start,
        long end,
        int step,
        boolean partial,
        @Schema(description = "지표별로 start부터 end까지 step초 간격의 값을 제공합니다. 누락되거나 유한하지 않은 값은 null입니다.")
        Map<String, List<Double>> series,
        List<Alert> alerts
) {
    public record Alert(
            String name,
            String severity,
            long start,
            @Schema(nullable = true, description = "경보 종료 추정 시각입니다. 조회 종료 시점에도 발령 중이면 null입니다.")
            @JsonInclude(JsonInclude.Include.ALWAYS)
            Long end
    ) {}
}
