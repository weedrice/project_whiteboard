package com.weedrice.whiteboard.domain.admin.controller;

import com.weedrice.whiteboard.domain.admin.dto.AdminMonitoringResponse;
import com.weedrice.whiteboard.domain.admin.service.AdminMonitoringService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitConfig
class AdminMonitoringControllerTest {

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity
    @Import(AdminMonitoringController.class)
    static class Config {}

    @Autowired
    private AdminMonitoringController controller;

    @MockitoBean
    private AdminMonitoringService service;

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void defaultsToDailyWindowAndForbidsDownstreamCaching() throws Exception {
        when(service.getMonitoring("24h")).thenReturn(new AdminMonitoringResponse(
                "24h", 0, 86400, 300, false, Map.of("backendUp", List.of(1d)), List.of()));
        MockMvcBuilders.standaloneSetup(controller).build()
                .perform(get("/api/v1/admin/monitoring"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.range").value("24h"))
                .andExpect(jsonPath("$.data.series.backendUp[0]").value(1.0));
    }

    @Test
    @WithMockUser(roles = "BOARD_ADMIN")
    void deniesOrdinaryAdminsBeforeReadingTheCache() {
        assertThatThrownBy(() -> controller.getMonitoring("24h")).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(service);
    }

    @Test
    void deniesUnauthenticatedCallers() {
        assertThatThrownBy(() -> controller.getMonitoring("24h"))
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class);
        verifyNoInteractions(service);
    }
}
