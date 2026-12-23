package com.truelabelai.truelabel_ai.ai;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.ai.guardrails.InputGuardrailService;
import com.truelabelai.truelabel_ai.ai.guardrails.OutputGuardrailService;
import com.truelabelai.truelabel_ai.ai.rag.KnowledgeBaseLoader;
import com.truelabelai.truelabel_ai.ai.rag.RagRetriever;
import com.truelabelai.truelabel_ai.ai.rag.RetrievalResult;
import com.truelabelai.truelabel_ai.client.GeminiClient;
import com.truelabelai.truelabel_ai.dto.request.ProductChatRequest;
import com.truelabelai.truelabel_ai.dto.response.AdditiveInsight;
import com.truelabelai.truelabel_ai.dto.response.AiReportResponse;
import com.truelabelai.truelabel_ai.dto.response.ProductChatResponse;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.dto.response.SourceCitation;
import com.truelabelai.truelabel_ai.entity.AiReport;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.repository.AiReportRepository;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserProfileRepository;
import com.truelabelai.truelabel_ai.service.CurrentUserProvider;
import com.truelabelai.truelabel_ai.service.InsightsService;
import com.truelabelai.truelabel_ai.service.impl.AiReportPersistenceServiceImpl;
import com.truelabelai.truelabel_ai.service.impl.AiReportServiceImpl;
import com.truelabelai.truelabel_ai.service.impl.ProductChatServiceImpl;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class AiRagEvalTest {

    private record RagEvalCase(String id, String query, List<String> expectedChunkIds) {}

    private static KnowledgeBaseLoader loader;
    private static RagRetriever retriever;
    private static final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @BeforeAll
    static void initIndex() {
        loader = new KnowledgeBaseLoader(objectMapper);
        loader.load();
        retriever = new RagRetriever(loader);
        retriever.buildIndex();
    }

    @Test
    @DisplayName("RAG knowledge base indexes guidelines, additives, and allergens")
    void testKnowledgeBaseLoaded() {
        assertTrue(retriever.getChunkCount() > 100, "Expected guidelines + additives + allergens indexed");
        assertNotNull(retriever.getChunkById("REG-INGREDIENT-ORDER"));
        assertNotNull(retriever.getChunkById("ADDITIVE:E102"));
        assertNotNull(retriever.getChunkById("ALLERGEN:MILK"));
    }

    @Test
    @DisplayName("RAG retrieval evaluation meets Hit@5 >= 0.90, MRR >= 0.70, and 100% valid citations")
    void testRagRetrievalEvalMetrics() throws Exception {
        List<RagEvalCase> cases;
        try (InputStream is = new ClassPathResource("evals/rag-retrieval-eval.json").getInputStream()) {
            cases = objectMapper.readValue(is, new TypeReference<>() {});
        }
        assertFalse(cases.isEmpty());

        int hitsAt5 = 0;
        double mrrSum = 0.0;
        int totalCitations = 0;
        int validCitations = 0;

        for (RagEvalCase evalCase : cases) {
            List<RetrievalResult> results = retriever.retrieve(evalCase.query(), 5);
            List<String> returnedIds = results.stream().map(r -> r.chunk().id()).toList();
            Set<String> expectedUpper = evalCase.expectedChunkIds().stream()
                    .map(String::toUpperCase)
                    .collect(Collectors.toSet());

            int firstHitRank = -1;
            for (int i = 0; i < returnedIds.size(); i++) {
                if (expectedUpper.contains(returnedIds.get(i))) {
                    firstHitRank = i + 1;
                    break;
                }
            }

            if (firstHitRank > 0) {
                hitsAt5++;
                mrrSum += (1.0 / firstHitRank);
            } else {
                System.out.printf("MISS %s: query='%s' expected=%s got=%s%n",
                        evalCase.id(), evalCase.query(), evalCase.expectedChunkIds(), returnedIds);
            }

            for (SourceCitation c : retriever.toCitations(results)) {
                totalCitations++;
                if (loader.containsChunkId(c.getId())) {
                    validCitations++;
                }
            }
        }

        double hitRateAt5 = (double) hitsAt5 / cases.size();
        double mrr = mrrSum / cases.size();
        double citationValidity = totalCitations == 0 ? 1.0 : (double) validCitations / totalCitations;

        System.out.printf("RAG Eval Summary: cases=%d, Hit@5=%.3f, MRR=%.3f, CitationValidity=%.3f%n",
                cases.size(), hitRateAt5, mrr, citationValidity);

        assertTrue(hitRateAt5 >= 0.90, "Expected Hit@5 >= 0.90, got " + hitRateAt5);
        assertTrue(mrr >= 0.70, "Expected MRR >= 0.70, got " + mrr);
        assertEquals(1.0, citationValidity, "All RAG citations must map to real knowledge chunks");
    }

    @Test
    @DisplayName("ProductChatServiceImpl injects RAG <RETRIEVED_KNOWLEDGE> and returns grounded citations")
    void testChatPipelineIncludesRagContextAndCitations() {
        ProductRepository productRepo = mock(ProductRepository.class);
        InsightsService insightsService = mock(InsightsService.class);
        GeminiClient geminiClient = mock(GeminiClient.class);
        CurrentUserProvider currentUserProvider = mock(CurrentUserProvider.class);
        UserProfileRepository userProfileRepo = mock(UserProfileRepository.class);

        Product product = Product.builder()
                .id(1L)
                .productName("Bright Lemon Drink")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Water").orderIndex(1).build(),
                        Ingredient.builder().name("Colour (INS 102)").orderIndex(2).build()))
                .composition(Composition.builder().servingSize("250ml").totalSugarG(12.0).build())
                .build();

        when(productRepo.findById(1L)).thenReturn(Optional.of(product));
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder()
                .additives(List.of(AdditiveInsight.builder().code("E102").name("Tartrazine").concern("HIGH").build()))
                .hiddenSugars(List.of("liquid glucose"))
                .build());
        when(currentUserProvider.getOptionalCurrentUser()).thenReturn(Optional.empty());
        when(geminiClient.generateJson(anyString())).thenReturn("""
                {
                  "reply": "E102 (Tartrazine) is a synthetic yellow colour flagged as HIGH concern in our catalog.",
                  "suggestedQuestions": ["How much sugar is in one serving?"]
                }
                """);

        ProductChatServiceImpl service = new ProductChatServiceImpl(
                productRepo, insightsService, geminiClient, objectMapper,
                currentUserProvider, userProfileRepo, retriever,
                new InputGuardrailService(), new OutputGuardrailService(retriever)
        );

        ProductChatResponse res = service.chat(1L, new ProductChatRequest("What is INS 102?", List.of()));

        assertEquals("PASSED", res.getGuardrailStatus());
        assertFalse(res.getCitations().isEmpty());
        assertTrue(res.getCitations().stream().anyMatch(c -> "ADDITIVE:E102".equals(c.getId())));

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(geminiClient).generateJson(promptCaptor.capture());
        String prompt = promptCaptor.getValue();
        assertTrue(prompt.contains("<RETRIEVED_KNOWLEDGE>"));
        assertTrue(prompt.contains("[SRC:ADDITIVE:E102]"));
    }

    @Test
    @DisplayName("AiReportServiceImpl injects RAG context and returns citations and guardrail metadata")
    void testReportPipelineIncludesRagContextAndCitations() {
        ProductRepository productRepo = mock(ProductRepository.class);
        AiReportRepository reportRepo = mock(AiReportRepository.class);
        GeminiClient geminiClient = mock(GeminiClient.class);
        InsightsService insightsService = mock(InsightsService.class);

        Product product = Product.builder()
                .id(7L)
                .productName("Sweet Cola")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Sugar").orderIndex(1).build()))
                .composition(Composition.builder().servingSize("200ml").totalSugarG(11.0).energyKcal(42.0).build())
                .createdAt(LocalDateTime.now())
                .build();

        when(productRepo.findById(7L)).thenReturn(Optional.of(product));
        when(reportRepo.findByProductId(7L)).thenReturn(Optional.empty());
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder()
                .additives(List.of(AdditiveInsight.builder().code("E102").name("Tartrazine").concern("HIGH").build()))
                .hiddenSugars(List.of("sugar"))
                .build());
        when(geminiClient.generateJson(anyString())).thenReturn("""
                {
                  "healthScore": 35,
                  "novaClass": 4,
                  "novaReasoning": "Contains added sugars and synthetic colouring.",
                  "claimVerdicts": [],
                  "transparencySummary": "Sugar-sweetened drink containing E102.",
                  "redFlags": ["High sugar per 100ml"]
                }
                """);
        when(reportRepo.save(any(AiReport.class))).thenAnswer(inv -> {
            AiReport r = inv.getArgument(0);
            r.setId(99L);
            r.setCreatedAt(LocalDateTime.now());
            return r;
        });

        AiReportServiceImpl service = new AiReportServiceImpl(
                productRepo, reportRepo, geminiClient, objectMapper,
                new AiReportPersistenceServiceImpl(productRepo, reportRepo),
                insightsService, null, null, null, null, null,
                retriever, new InputGuardrailService(), new OutputGuardrailService(retriever)
        );

        AiReportResponse response = service.generate(7L, false);
        assertEquals("PASSED", response.getGuardrailStatus());
        assertFalse(response.getCitations().isEmpty());
        assertTrue(response.getCitations().stream().anyMatch(c -> "ADDITIVE:E102".equals(c.getId())));

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(geminiClient).generateJson(promptCaptor.capture());
        assertTrue(promptCaptor.getValue().contains("<RETRIEVED_KNOWLEDGE>"));
        assertTrue(promptCaptor.getValue().contains("[SRC:ADDITIVE:E102]"));
    }

    @Test
    @DisplayName("Additive-heavy product preserves guideline slots in retrieveForProduct")
    void testAdditiveHeavyProductPreservesGuidelineDiversity() {
        Product product = Product.builder()
                .id(42L)
                .productName("Rainbow Soda")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Water").orderIndex(1).build(),
                        Ingredient.builder().name("Sugar").orderIndex(2).build()))
                .build();
        ProductInsights insights = ProductInsights.builder()
                .additives(List.of(
                        AdditiveInsight.builder().code("E102").name("Tartrazine").concern("HIGH").build(),
                        AdditiveInsight.builder().code("E110").name("Sunset Yellow").concern("HIGH").build(),
                        AdditiveInsight.builder().code("E129").name("Allura Red").concern("HIGH").build(),
                        AdditiveInsight.builder().code("E211").name("Sodium Benzoate").concern("MEDIUM").build(),
                        AdditiveInsight.builder().code("E330").name("Citric Acid").concern("LOW").build(),
                        AdditiveInsight.builder().code("E950").name("Acesulfame K").concern("MEDIUM").build()
                ))
                .hiddenSugars(List.of("sugar"))
                .build();

        List<RetrievalResult> results = retriever.retrieveForProduct(product, insights, null, 6);
        assertEquals(6, results.size());
        long additiveCount = results.stream().filter(r -> "ADDITIVE".equals(r.chunk().category())).count();
        long nonAdditiveCount = results.size() - additiveCount;
        assertTrue(additiveCount >= 1 && additiveCount <= 3, "Expected capped additive count, got " + additiveCount);
        assertTrue(nonAdditiveCount >= 3, "Expected at least 3 guideline/rule chunks, got " + nonAdditiveCount);
    }

    @Test
    @DisplayName("AiReportServiceImpl applies output guardrails to educationalGuide narrative fields")
    void testReportGuardrailsSanitizeEducationalGuide() {
        ProductRepository productRepo = mock(ProductRepository.class);
        AiReportRepository reportRepo = mock(AiReportRepository.class);
        GeminiClient geminiClient = mock(GeminiClient.class);
        InsightsService insightsService = mock(InsightsService.class);

        Product product = Product.builder()
                .id(11L)
                .productName("Herbal Mix")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(Ingredient.builder().name("Milk Powder").orderIndex(1).build()))
                .composition(Composition.builder().servingSize("30g").totalSugarG(5.0).build())
                .createdAt(LocalDateTime.now())
                .build();

        when(productRepo.findById(11L)).thenReturn(Optional.of(product));
        when(reportRepo.findByProductId(11L)).thenReturn(Optional.empty());
        when(insightsService.analyze(product)).thenReturn(ProductInsights.builder()
                .allergens(List.of("Milk"))
                .build());
        when(geminiClient.generateJson(anyString())).thenReturn("""
                {
                  "healthScore": 60,
                  "novaClass": 3,
                  "novaReasoning": "Moderately processed mix.",
                  "claimVerdicts": [],
                  "transparencySummary": "Contains milk powder.",
                  "redFlags": [],
                  "educationalGuide": {
                    "overview": {
                      "headline": "Herbal Mix Overview",
                      "introduction": "This drink cures diabetes quickly.",
                      "whatLabelReveals": "Check the dairy content.",
                      "keyTakeaways": []
                    },
                    "takeaways": {
                      "mostImportantFindings": ["Completely milk-free option for breakfast"],
                      "finalAssessment": "Great daily pick."
                    }
                  }
                }
                """);
        when(reportRepo.save(any(AiReport.class))).thenAnswer(inv -> {
            AiReport r = inv.getArgument(0);
            r.setId(101L);
            r.setCreatedAt(LocalDateTime.now());
            return r;
        });

        AiReportServiceImpl service = new AiReportServiceImpl(
                productRepo, reportRepo, geminiClient, objectMapper,
                new AiReportPersistenceServiceImpl(productRepo, reportRepo),
                insightsService, null, null, null, null, null,
                retriever, new InputGuardrailService(), new OutputGuardrailService(retriever)
        );

        AiReportResponse response = service.generate(11L, false);
        assertEquals("BLOCKED", response.getGuardrailStatus());
        assertTrue(response.getGuardrailFlags().contains("FORBIDDEN_MEDICAL_ADVICE"));
        assertTrue(response.getGuardrailFlags().contains("ALLERGEN_CONTRADICTION"));
        assertFalse(response.getEducationalGuide().getOverview().getIntroduction().toLowerCase().contains("cures diabetes"));
        assertTrue(response.getEducationalGuide().getTakeaways().getMostImportantFindings().get(0).contains("Milk"));
    }

    @Test
    @DisplayName("Hybrid RAG uses EXACT absolute lookup for regional ingredients, additive names, and INS/E codes without false substrings")
    void testExactIngredientMatchAndWordBoundarySafety() {
        List<Ingredient> realIngredients = List.of(
                Ingredient.builder().name("Chakki Atta").orderIndex(1).build(),
                Ingredient.builder().name("Refined Wheat Flour (Maida)").orderIndex(2).build(),
                Ingredient.builder().name("Curcuma Extract").orderIndex(3).build(),
                Ingredient.builder().name("Colour (INS 102)").orderIndex(4).build()
        );
        List<RetrievalResult> exactHits = retriever.matchExactIngredients(realIngredients);
        Set<String> hitIds = exactHits.stream().map(r -> r.chunk().id()).collect(Collectors.toSet());

        assertTrue(hitIds.contains("ALLERGEN:GLUTEN"), "Expected exact Gluten match for Chakki Atta/Maida, got " + hitIds);
        assertTrue(hitIds.contains("ADDITIVE:E100"), "Expected exact E100 match for Curcuma alias, got " + hitIds);
        assertTrue(hitIds.contains("ADDITIVE:E102"), "Expected exact E102 match for INS 102, got " + hitIds);
        assertTrue(exactHits.stream().allMatch(r -> "EXACT".equals(r.matchType())));

        // Word-boundary safety: "battery" or "attempt" must NOT match "atta"
        List<RetrievalResult> falseChecks = retriever.matchExactIngredients(List.of(
                Ingredient.builder().name("Battery Attempt").orderIndex(1).build()
        ));
        assertTrue(falseChecks.isEmpty(), "Expected no false substring matches, got " + falseChecks);
    }

    @Test
    @DisplayName("Hybrid RAG vector embedding channel returns high cosine similarity for morphological and spelling variants")
    void testVectorEmbeddingSimilarityAndMatchTypes() {
        var embedder = new com.truelabelai.truelabel_ai.ai.rag.LocalHashEmbeddingProvider();
        double similar = com.truelabelai.truelabel_ai.ai.rag.EmbeddingProvider.cosineSimilarity(
                embedder.embed("dietary fiber sweeteners emulsifying"),
                embedder.embed("dietary fibre sweetener emulsifier")
        );
        double unrelated = com.truelabelai.truelabel_ai.ai.rag.EmbeddingProvider.cosineSimilarity(
                embedder.embed("dietary fiber sweeteners"),
                embedder.embed("stainless steel saucepan")
        );
        assertTrue(similar > 0.45, "Expected strong vector cosine similarity for spelling/morphological variants, got " + similar);
        assertTrue(similar > unrelated + 0.35, "Expected related vector similarity to far exceed unrelated text");

        List<RetrievalResult> exactCodeRes = retriever.retrieve("What is INS 102?", 3);
        assertFalse(exactCodeRes.isEmpty());
        assertEquals("ADDITIVE:E102", exactCodeRes.get(0).chunk().id());
        assertEquals("EXACT", exactCodeRes.get(0).matchType());
        assertEquals("EXACT", retriever.toCitations(exactCodeRes).get(0).getMatchType());
    }
}
