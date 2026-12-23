package com.truelabelai.truelabel_ai.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.client.GeminiApiClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ProductCatalogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private GeminiApiClient geminiApiClient;

    private final String mockOcrJson = """
            {
              "productName": "Crunchy Granola Clusters",
              "ingredients": [
                {
                  "name": "Whole Grain Oats",
                  "percentage": 65.0
                },
                {
                  "name": "Almonds",
                  "percentage": 15.0
                }
              ],
              "claims": [
                {
                  "claimText": "100% Whole Grain",
                  "stated": true
                }
              ],
              "composition": {
                "energyKcal": 450.0,
                "proteinG": 10.0,
                "fatG": 18.0,
                "carbohydratesG": 60.0,
                "sugarsG": 12.0,
                "fiberG": 8.0,
                "sodiumMg": 150.0
              }
            }
            """;

    @Test
    @DisplayName("Uploading the same label twice returns 201 then 200 with identical product ID; list paginates and filters")
    void testUploadDeduplicationAndCatalogQuerying() throws Exception {
        when(geminiApiClient.generateContentWithVision(anyString(), anyString(), any()))
                .thenReturn(mockOcrJson);

        MockMultipartFile image1 = new MockMultipartFile(
                "image", "granola.png", "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 'I', 'H', 'D', 'R'}
        );

        var adminJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));

        // First upload -> 201 Created
        MvcResult firstResult = mockMvc.perform(multipart("/api/v1/products/upload-image").file(image1).with(adminJwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.productName").value("Crunchy Granola Clusters"))
                .andReturn();

        JsonNode firstNode = objectMapper.readTree(firstResult.getResponse().getContentAsString());
        long firstId = firstNode.get("id").asLong();

        // Second upload with identical label content -> 200 OK with same ID
        MvcResult secondResult = mockMvc.perform(multipart("/api/v1/products/upload-image").file(image1).with(adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstId))
                .andExpect(jsonPath("$.productName").value("Crunchy Granola Clusters"))
                .andReturn();

        JsonNode secondNode = objectMapper.readTree(secondResult.getResponse().getContentAsString());
        long secondId = secondNode.get("id").asLong();
        assertEquals(firstId, secondId, "Duplicate upload should return existing product with the same ID");

        // Verify GET /api/v1/products with filtering by name
        mockMvc.perform(get("/api/v1/products")
                        .with(adminJwt)
                        .param("name", "crunchy")
                        .param("page", "0")
                        .param("size", "10")
                        .param("sort", "createdAt,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content[0].id").value(firstId))
                .andExpect(jsonPath("$.content[0].productName").value("Crunchy Granola Clusters"))
                .andExpect(jsonPath("$.totalElements").isNumber())
                .andExpect(jsonPath("$.size").value(10));

        // Cleanup: DELETE /api/v1/products/{id} -> 204
        mockMvc.perform(delete("/api/v1/products/" + firstId).with(adminJwt))
                .andExpect(status().isNoContent());

        // Verify product no longer exists -> 404
        mockMvc.perform(get("/api/v1/products/" + firstId).with(adminJwt))
                .andExpect(status().isNotFound());
    }
}
