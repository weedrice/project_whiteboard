package com.weedrice.whiteboard.domain.admin.controller;

import com.weedrice.whiteboard.domain.admin.dto.AdminMonitoringResponse;
import com.weedrice.whiteboard.domain.admin.service.AdminMonitoringService;
import com.weedrice.whiteboard.domain.user.entity.Role;
import com.weedrice.whiteboard.global.common.ApiResponse;
import com.weedrice.whiteboard.global.common.ApiResponses;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.Parameter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@PreAuthorize("hasRole('" + Role.SUPER_ADMIN + "')")
public class AdminMonitoringController {

    private final AdminMonitoringService monitoringService;

    @GetMapping("/api/v1/admin/monitoring")
    public ResponseEntity<ApiResponse<AdminMonitoringResponse>> getMonitoring(
            @Parameter(schema = @Schema(allowableValues = {"1h", "6h", "24h", "3d", "7d"}))
            @RequestParam(defaultValue = "24h") String range) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponses.ok(monitoringService.getMonitoring(range)));
    }
}
