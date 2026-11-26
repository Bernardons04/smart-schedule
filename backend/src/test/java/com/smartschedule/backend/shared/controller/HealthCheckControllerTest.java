package com.smartschedule.backend.shared.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartschedule.backend.common.config.CorsConfig;
import com.smartschedule.backend.common.config.SecurityConfig;
import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.identity.config.JwtAuthenticationConverter;
import com.smartschedule.backend.identity.config.SupabaseJwtProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = HealthCheckController.class)
@Import({
    TimeConfig.class,
    CorsConfig.class,
    SecurityConfig.class,
    JwtAuthenticationConverter.class,
    SupabaseJwtProperties.class
})
class HealthCheckControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldReturnHealthStatusUp() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"))
            .andExpect(jsonPath("$.service").value("smartschedule-backend"))
            .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }
}
