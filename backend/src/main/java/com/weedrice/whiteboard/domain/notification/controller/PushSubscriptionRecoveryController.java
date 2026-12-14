package com.weedrice.whiteboard.domain.notification.controller;

import com.weedrice.whiteboard.domain.notification.dto.PushSubscriptionRequest;
import com.weedrice.whiteboard.domain.notification.service.PushSubscriptionService;
import com.weedrice.whiteboard.global.common.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PushSubscriptionRecoveryController {

    private final PushSubscriptionService pushSubscriptionService;

    @PostMapping("/api/v1/push/subscription-recovery-status")
    public ApiResponse<Boolean> getSubscriptionRecoveryStatus(@Valid @RequestBody PushSubscriptionRequest request) {
        return ApiResponse.success(pushSubscriptionService.isRecoverable(request));
    }
}
