package com.truelabelai.truelabel_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.response.AiReportResponse;
import com.truelabelai.truelabel_ai.dto.response.ClaimVerdict;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.service.AiReportService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AiReportController.class)
@WithMockUser(roles = "ADMIN")
class AiReportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private AiReportService aiReportService;

    @Test
    @DisplayName("POST /api/v1/products/{productId}/report returns 201 when new report is generated")
    void testGenerateReportNewReturns201() throws Exception {
        AiReportResponse response = AiReportResponse.builder()
                .id(1L)
                .productId(10L)
                .healthScore(85)
                .novaClass(1)
                .novaReasoning("Minimally processed")
                .claimVerdicts(List.of(
                        new ClaimVerdict("100% Whole Grain", "VERIFIED", "Confirmed by ingredient list")
                ))
                .transparencySummary("Clear labeling")
                .redFlags(List.of())
                .generatedAt(LocalDateTime.now())
                .cached(false)
                .build();

        when(aiReportService.generate(10L, false)).thenReturn(response);

        mockMvc.perform(post("/api/v1/products/10/report?force=false"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.healthScore").value(85))
                .andExpect(jsonPath("$.novaClass").value(1))
                .andExpect(jsonPath("$.cached").value(false));
    }

    @Test
    @DisplayName("POST /api/v1/products/{productId}/report returns 200 when cached report is returned")
    void testGenerateReportCachedReturns200() throws Exception {
        AiReportResponse response = AiReportResponse.builder()
                .id(1L)
                .productId(10L)
                .healthScore(85)
                .novaClass(1)
                .novaReasoning("Minimally processed")
                .claimVerdicts(List.of())
                .transparencySummary("Clear labeling")
                .redFlags(List.of())
                .generatedAt(LocalDateTime.now())
                .cached(true)
                .build();

        when(aiReportService.generate(10L, false)).thenReturn(response);

        mockMvc.perform(post("/api/v1/products/10/report?force=false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.healthScore").value(85))
                .andExpect(jsonPath("$.cached").value(true));
    }

    @Test
    @DisplayName("GET /api/v1/products/{productId}/report returns 404 if none exists")
    void testGetReportMissingReturns404() throws Exception {
        when(aiReportService.getReportByProductId(999L))
                .thenThrow(new ResourceNotFoundException("AI report not found for product id: 999"));

        mockMvc.perform(get("/api/v1/products/999/report"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("GET /api/v1/products/{productId}/report returns 200 with report if present")
    void testGetReportExistingReturns200() throws Exception {
        AiReportResponse response = AiReportResponse.builder()
                .id(5L)
                .productId(12L)
                .healthScore(90)
                .novaClass(1)
                .cached(true)
                .build();

        when(aiReportService.getReportByProductId(12L)).thenReturn(response);

        mockMvc.perform(get("/api/v1/products/12/report"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.healthScore").value(90))
                .andExpect(jsonPath("$.cached").value(true));
    }
}
