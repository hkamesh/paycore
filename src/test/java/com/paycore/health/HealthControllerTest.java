package com.paycore.health;

import com.paycore.config.SecurityConfig;
import com.paycore.config.PayCoreProperties;
import com.paycore.security.JwtAuthenticationFilter;
import com.paycore.security.TokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(HealthController.class)
@Import({SecurityConfig.class, PayCoreProperties.class, TokenService.class, JwtAuthenticationFilter.class})
class HealthControllerTest {
    @Autowired MockMvc mockMvc;
    @Test void healthEndpointReturnsUp() throws Exception {
        mockMvc.perform(get("/api/v1/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("paycore-api"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }
    @Test void unknownRouteRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/not-yet-implemented")).andExpect(status().isUnauthorized());
    }
}
