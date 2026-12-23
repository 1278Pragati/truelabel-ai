package com.truelabelai.truelabel_ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.client.GeminiClient;
import com.truelabelai.truelabel_ai.dto.request.ProductChatRequest;
import com.truelabelai.truelabel_ai.dto.response.ProductChatResponse;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.entity.UserProfile;
import com.truelabelai.truelabel_ai.enums.DietPreference;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserProfileRepository;
import com.truelabelai.truelabel_ai.service.impl.ProductChatServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductChatServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private InsightsService insightsService;

    @Mock
    private GeminiClient geminiClient;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @Mock
    private UserProfileRepository userProfileRepository;

    private ProductChatServiceImpl chatService;

    @BeforeEach
    void setUp() {
        chatService = new ProductChatServiceImpl(
                productRepository,
                insightsService,
                geminiClient,
                new ObjectMapper(),
                currentUserProvider,
                userProfileRepository
        );
    }

    @Test
    @DisplayName("chat grounds Gemini prompt in product label data and user profile and parses JSON reply")
    void testChatGroundedReply() {
        Product product = Product.builder()
                .id(10L)
                .productName("Almond Flour & Cacao Cookie")
                .inputType(InputType.URL)
                .ingredients(List.of(Ingredient.builder().name("Almond Flour").percentage(58.0).orderIndex(1).build()))
                .composition(Composition.builder().servingSize("35g").energyKcal(552.0).totalSugarG(8.6).build())
                .build();

        when(productRepository.findById(10L)).thenReturn(Optional.of(product));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder()
                .allergens(List.of("Tree Nuts"))
                .addedSugarTerms(List.of("coconut sugar"))
                .build());
        when(currentUserProvider.getOptionalCurrentUser()).thenReturn(Optional.of(User.builder().id(5L).build()));
        when(userProfileRepository.findByUserId(5L)).thenReturn(Optional.of(
                UserProfile.builder().userId(5L).dietPreference(DietPreference.VEGAN).allergens(List.of("Milk")).build()
        ));
        when(geminiClient.generateJson(anyString())).thenReturn("""
                {
                  "reply": "These cookies are made mainly of almonds (58%) with moderate sugar from coconut sugar.",
                  "suggestedQuestions": ["How many calories in 1 cookie?"]
                }
                """);

        ProductChatRequest req = new ProductChatRequest(
                "Explain this in simple words",
                List.of(new ProductChatRequest.ChatTurn("user", "Earlier question"))
        );

        ProductChatResponse res = chatService.chat(10L, req);

        assertNotNull(res);
        assertTrue(res.getReply().contains("58%"));
        assertEquals(List.of("How many calories in 1 cookie?"), res.getSuggestedQuestions());
        assertEquals("AI-generated, informational only, not medical advice.", res.getDisclaimer());

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(geminiClient).generateJson(captor.capture());
        String prompt = captor.getValue();
        assertTrue(prompt.contains("Almond Flour (58.0%)"));
        assertTrue(prompt.contains("VEGAN"));
        assertTrue(prompt.contains("Explain this in simple words"));
    }

    @Test
    @DisplayName("chat throws ResourceNotFoundException when product is missing")
    void testChatProductNotFound() {
        when(productRepository.findById(999L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> chatService.chat(999L, new ProductChatRequest("Hello", null)));
    }
}
