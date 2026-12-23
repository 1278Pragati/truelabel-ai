package com.truelabelai.truelabel_ai;

import com.truelabelai.truelabel_ai.dto.request.LoginRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = {
        "app.rate-limit.enabled=true",
        "app.rate-limit.auth.limit-per-minute=2"
})
class RateLimiterE2EIT extends BaseIT {

    @Test
    @DisplayName("Scenario 8: rate limit returns 429 after configured quota is exhausted")
    void testScenario8_RateLimitReturns429AfterQuotaExhausted() throws Exception {
        String testIp = "198.51.100.42";
        LoginRequest req = new LoginRequest("testuser@truelabel.ai", "wrong-password");
        String payload = objectMapper.writeValueAsString(req);

        // Request 1: Consumes 1st token -> remaining = 1
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(request -> {
                            request.setRemoteAddr(testIp);
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(header().string("X-RateLimit-Remaining", "1"));

        // Request 2: Consumes 2nd token -> remaining = 0
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(request -> {
                            request.setRemoteAddr(testIp);
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(header().string("X-RateLimit-Remaining", "0"));

        // Request 3: Quota exhausted -> HTTP 429 Too Many Requests
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(request -> {
                            request.setRemoteAddr(testIp);
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(header().string("X-RateLimit-Remaining", "0"))
                .andExpect(jsonPath("$.status", equalTo(429)))
                .andExpect(jsonPath("$.errorCode", equalTo("RATE_LIMITED")))
                .andExpect(jsonPath("$.message", notNullValue()));
    }
}
