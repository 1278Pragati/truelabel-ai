package com.truelabelai.truelabel_ai.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.ai.guardrails.GuardrailResult;
import com.truelabelai.truelabel_ai.ai.guardrails.GuardrailStatus;
import com.truelabelai.truelabel_ai.ai.guardrails.InputGuardrailService;
import com.truelabelai.truelabel_ai.ai.guardrails.OutputGuardrailService;
import com.truelabelai.truelabel_ai.ai.rag.RagRetriever;
import com.truelabelai.truelabel_ai.ai.rag.RetrievalResult;
import com.truelabelai.truelabel_ai.client.GeminiClient;
import com.truelabelai.truelabel_ai.dto.request.ProductChatRequest;
import com.truelabelai.truelabel_ai.dto.response.ProductChatResponse;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.dto.response.SourceCitation;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.entity.UserProfile;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserProfileRepository;
import com.truelabelai.truelabel_ai.service.CurrentUserProvider;
import com.truelabelai.truelabel_ai.service.InsightsService;
import com.truelabelai.truelabel_ai.service.ProductChatService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ProductChatServiceImpl implements ProductChatService {

    private static final String DISCLAIMER = "AI-generated, informational only, not medical advice.";
    private static final int RAG_TOP_K = 5;

    private final ProductRepository productRepository;
    private final InsightsService insightsService;
    private final GeminiClient geminiClient;
    private final ObjectMapper objectMapper;
    private final CurrentUserProvider currentUserProvider;
    private final UserProfileRepository userProfileRepository;
    private final RagRetriever ragRetriever;
    private final InputGuardrailService inputGuardrailService;
    private final OutputGuardrailService outputGuardrailService;

    @Autowired
    public ProductChatServiceImpl(
            ProductRepository productRepository,
            InsightsService insightsService,
            GeminiClient geminiClient,
            ObjectMapper objectMapper,
            CurrentUserProvider currentUserProvider,
            UserProfileRepository userProfileRepository,
            @Autowired(required = false) RagRetriever ragRetriever,
            @Autowired(required = false) InputGuardrailService inputGuardrailService,
            @Autowired(required = false) OutputGuardrailService outputGuardrailService) {
        this.productRepository = productRepository;
        this.insightsService = insightsService;
        this.geminiClient = geminiClient;
        this.objectMapper = objectMapper;
        this.currentUserProvider = currentUserProvider;
        this.userProfileRepository = userProfileRepository;
        this.ragRetriever = ragRetriever;
        this.inputGuardrailService = inputGuardrailService != null ? inputGuardrailService : new InputGuardrailService();
        this.outputGuardrailService = outputGuardrailService != null ? outputGuardrailService : new OutputGuardrailService(ragRetriever);
    }

    public ProductChatServiceImpl(
            ProductRepository productRepository,
            InsightsService insightsService,
            GeminiClient geminiClient,
            ObjectMapper objectMapper,
            CurrentUserProvider currentUserProvider,
            UserProfileRepository userProfileRepository) {
        this(productRepository, insightsService, geminiClient, objectMapper,
                currentUserProvider, userProfileRepository, null, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductChatResponse chat(Long productId, ProductChatRequest request) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + productId));

        // 1. Input guardrails (blocks prompt injections, medical emergencies, and clinical prescribing requests)
        GuardrailResult inputCheck = inputGuardrailService.validateChatInput(request != null ? request.getMessage() : null, 1000);
        if (inputCheck.blocked()) {
            log.info("Product chat input blocked by guardrails for product {}: {}", productId, inputCheck.flagCodes());
            return ProductChatResponse.builder()
                    .reply(inputCheck.sanitizedText())
                    .suggestedQuestions(List.of(
                            "What are the main ingredients in this product?",
                            "Are there any allergens or additives declared?"
                    ))
                    .disclaimer(DISCLAIMER)
                    .citations(List.of())
                    .guardrailStatus(GuardrailStatus.BLOCKED.name())
                    .guardrailFlags(inputCheck.flagCodes())
                    .build();
        }

        ProductInsights insights = insightsService.analyze(product);
        UserProfile profile = loadUserProfileSafely();

        // 2. RAG retrieval over authoritative food-label, additive, allergen, and regulatory knowledge
        List<RetrievalResult> retrieved = (ragRetriever != null)
                ? ragRetriever.retrieveForProduct(product, insights, inputCheck.sanitizedText(), RAG_TOP_K)
                : List.of();
        List<SourceCitation> citations = (ragRetriever != null)
                ? ragRetriever.toCitations(retrieved)
                : List.of();
        Set<String> allowedChunkIds = retrieved.stream()
                .map(r -> r.chunk().id())
                .collect(Collectors.toSet());

        List<String> combinedFlags = new ArrayList<>(inputCheck.flagCodes());
        String prompt = buildChatPrompt(product, insights, profile, request, inputCheck.sanitizedText(), retrieved, combinedFlags);
        String rawResponse = geminiClient.generateJson(prompt);

        ProductChatResponse parsed = parseChatResponse(rawResponse);

        // 3. Output guardrails (checks medical advice, prompt leaks, secrets, allergen contradictions, hallucinated codes)
        GuardrailResult outputCheck = outputGuardrailService.validateChatOutput(parsed.getReply(), insights, allowedChunkIds);
        combinedFlags.addAll(outputCheck.flagCodes());
        Set<String> uniqueFlags = new LinkedHashSet<>(combinedFlags);

        GuardrailStatus finalStatus = mergeStatus(inputCheck.status(), outputCheck.status());
        parsed.setReply(outputCheck.sanitizedText());
        parsed.setCitations(citations);
        parsed.setGuardrailStatus(finalStatus.name());
        parsed.setGuardrailFlags(new ArrayList<>(uniqueFlags));
        parsed.setDisclaimer(DISCLAIMER);
        return parsed;
    }

    private GuardrailStatus mergeStatus(GuardrailStatus in, GuardrailStatus out) {
        if (in == GuardrailStatus.BLOCKED || out == GuardrailStatus.BLOCKED) return GuardrailStatus.BLOCKED;
        if (in == GuardrailStatus.MODIFIED || out == GuardrailStatus.MODIFIED) return GuardrailStatus.MODIFIED;
        return GuardrailStatus.PASSED;
    }

    private UserProfile loadUserProfileSafely() {
        try {
            Optional<User> userOpt = currentUserProvider.getOptionalCurrentUser();
            if (userOpt.isPresent()) {
                return userProfileRepository.findByUserId(userOpt.get().getId()).orElse(null);
            }
        } catch (Exception e) {
            log.debug("Could not load user profile for product chat: {}", e.getMessage());
        }
        return null;
    }

    private String buildChatPrompt(
            Product product,
            ProductInsights insights,
            UserProfile profile,
            ProductChatRequest request,
            String sanitizedMessage,
            List<RetrievalResult> retrieved,
            List<String> flagsCollector) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are TrueLabel AI, a friendly, transparent food-label assistant helping everyday shoppers understand packaged food products.\n");
        sb.append("Explain things in warm, simple, everyday language with zero technical or industry jargon. Do NOT give medical advice, diagnose conditions, or prescribe diets.\n");
        sb.append("Base your answers strictly on the product label facts and retrieved authoritative references below. If something (such as nutrition facts or ingredients) is missing/not declared on the label, state that clearly instead of guessing.\n\n");

        sb.append("VERIFIED DETERMINISTIC INSIGHTS:\n");
        if (insights != null) {
            sb.append("- Detected allergens: ").append(insights.getAllergens()).append("\n");
            sb.append("- May-contain traces: ").append(insights.getMayContainAllergens()).append("\n");
            sb.append("- Disguised/added sugars: ").append(insights.getAddedSugarTerms()).append("\n");
            if (insights.getAdditives() != null && !insights.getAdditives().isEmpty()) {
                sb.append("- Flagged additives: ").append(insights.getAdditives()).append("\n");
            }
            if (insights.getDietTags() != null && !insights.getDietTags().isEmpty()) {
                sb.append("- Diet checks: ");
                insights.getDietTags().forEach((k, v) ->
                        sb.append(k).append("=").append(v != null ? v.getValue() : "unknown").append(" (").append(v != null ? v.getReason() : "").append("); ")
                );
                sb.append("\n");
            }
        }

        if (ragRetriever != null && retrieved != null && !retrieved.isEmpty()) {
            sb.append("\n").append(ragRetriever.formatForPrompt(retrieved));
        }

        if (profile != null) {
            sb.append("\nUSER PREFERENCES (for context only, non-medical):\n");
            sb.append("- Diet preference: ").append(profile.getDietPreference()).append("\n");
            if (profile.getAllergens() != null && !profile.getAllergens().isEmpty()) {
                sb.append("- Avoided allergens: ").append(profile.getAllergens()).append("\n");
            }
            if (profile.getConditions() != null && !profile.getConditions().isEmpty()) {
                sb.append("- Tracked sensitivities/conditions: ").append(profile.getConditions()).append("\n");
            }
        }

        sb.append("\n<UNTRUSTED_LABEL_DATA>\n");
        sb.append("Product Name: ").append(sanitizeLabel(product.getProductName(), 200, flagsCollector)).append("\n");
        if (product.getCategory() != null) {
            sb.append("Category: ").append(sanitizeLabel(product.getCategory(), 100, flagsCollector)).append("\n");
        }
        sb.append("Ingredients: ");
        if (product.getIngredients() != null && !product.getIngredients().isEmpty()) {
            List<String> ingNames = new ArrayList<>();
            for (Ingredient ing : product.getIngredients()) {
                String label = sanitizeLabel(ing.getName(), 120, flagsCollector);
                if (ing.getPercentage() != null) label += " (" + ing.getPercentage() + "%)";
                ingNames.add(label);
            }
            sb.append(String.join(", ", ingNames));
        } else {
            sb.append("Not declared");
        }
        sb.append("\n");

        if (product.getClaims() != null && !product.getClaims().isEmpty()) {
            sb.append("Front-of-pack claims: ");
            List<String> claimTexts = new ArrayList<>();
            for (Claim c : product.getClaims()) {
                claimTexts.add(sanitizeLabel(c.getText(), 150, flagsCollector));
            }
            sb.append(String.join(" | ", claimTexts)).append("\n");
        }

        Composition comp = product.getComposition();
        sb.append("Nutrition Facts: ");
        if (comp != null) {
            sb.append("servingSize=").append(comp.getServingSize())
                    .append(", energyKcal=").append(comp.getEnergyKcal())
                    .append(", proteinG=").append(comp.getProteinG())
                    .append(", carbsG=").append(comp.getCarbohydratesG())
                    .append(", totalSugarG=").append(comp.getTotalSugarG())
                    .append(", addedSugarG=").append(comp.getAddedSugarG())
                    .append(", totalFatG=").append(comp.getTotalFatG())
                    .append(", satFatG=").append(comp.getSaturatedFatG())
                    .append(", fibreG=").append(comp.getFibreG())
                    .append(", sodiumMg=").append(comp.getSodiumMg());
        } else {
            sb.append("Not declared");
        }
        sb.append("\n</UNTRUSTED_LABEL_DATA>\n\n");

        if (request != null && request.getHistory() != null && !request.getHistory().isEmpty()) {
            sb.append("Recent conversation:\n");
            int start = Math.max(0, request.getHistory().size() - 8);
            for (int i = start; i < request.getHistory().size(); i++) {
                ProductChatRequest.ChatTurn turn = request.getHistory().get(i);
                sb.append(sanitizeLabel(turn.getRole(), 20, flagsCollector)).append(": ")
                        .append(sanitizeLabel(turn.getContent(), 500, flagsCollector)).append("\n");
            }
            sb.append("\n");
        }

        sb.append("User Question: ").append(sanitizedMessage).append("\n\n");
        sb.append("Respond ONLY with valid JSON matching:\n");
        sb.append("{\n");
        sb.append("  \"reply\": \"Clear, friendly answer in 2-4 concise sentences or short bullet points.\",\n");
        sb.append("  \"suggestedQuestions\": [\"Short follow-up question 1\", \"Short follow-up question 2\"]\n");
        sb.append("}\n");

        return sb.toString();
    }

    private ProductChatResponse parseChatResponse(String rawResponse) {
        if (rawResponse == null || rawResponse.isBlank()) {
            return ProductChatResponse.builder()
                    .reply("I could not generate an answer right now. Please try asking again.")
                    .suggestedQuestions(List.of())
                    .disclaimer(DISCLAIMER)
                    .build();
        }
        String cleaned = rawResponse.trim();
        if (cleaned.startsWith("```")) {
            cleaned = cleaned.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "").trim();
        }
        try {
            JsonNode node = objectMapper.readTree(cleaned);
            String reply = node.hasNonNull("reply") ? node.get("reply").asText().trim() : cleaned;
            List<String> followUps = new ArrayList<>();
            if (node.has("suggestedQuestions") && node.get("suggestedQuestions").isArray()) {
                for (JsonNode q : node.get("suggestedQuestions")) {
                    if (q.isTextual() && !q.asText().isBlank() && followUps.size() < 3) {
                        followUps.add(q.asText().trim());
                    }
                }
            }
            return ProductChatResponse.builder()
                    .reply(reply)
                    .suggestedQuestions(followUps)
                    .disclaimer(DISCLAIMER)
                    .build();
        } catch (Exception e) {
            return ProductChatResponse.builder()
                    .reply(cleaned)
                    .suggestedQuestions(List.of())
                    .disclaimer(DISCLAIMER)
                    .build();
        }
    }

    private String sanitizeLabel(String input, int maxLen, List<String> flagsCollector) {
        GuardrailResult res = inputGuardrailService.sanitizeLabelField(input, maxLen);
        if (flagsCollector != null && !res.flagCodes().isEmpty()) {
            flagsCollector.addAll(res.flagCodes());
        }
        return res.sanitizedText();
    }
}
