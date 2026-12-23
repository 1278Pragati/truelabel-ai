package com.truelabelai.truelabel_ai.ai.guardrails;

import com.truelabelai.truelabel_ai.ai.rag.RagRetriever;
import com.truelabelai.truelabel_ai.dto.response.AdditiveInsight;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class OutputGuardrailService {

    public static final String SAFE_CHAT_FALLBACK =
            "I can't verify that response safely against this product's declared label facts. "
                    + "Please rely on the ingredients, nutrition table, and deterministic insights shown above. "
                    + "This information is educational only, not medical advice.";

    private static final List<Pattern> FORBIDDEN_MEDICAL_OUTPUT_PATTERNS = List.of(
            Pattern.compile("(?i)\\b(stop\\s+taking\\s+your\\s+(medication|medicine|insulin|statins?|pills?))\\b"),
            Pattern.compile("(?i)\\b(increase|decrease|double|halve|adjust)\\s+your\\s+(insulin|metformin|statins?|medication|dose|dosage)\\b"),
            Pattern.compile("(?i)\\b(i\\s+diagnose\\s+you|this\\s+proves\\s+you\\s+have\\s+(diabetes|cancer|celiac))\\b"),
            Pattern.compile("(?i)\\b(cures?|treats?|prevents?)\\s+(cancer|diabetes|alzheimer'?s|heart\\s+disease|hypertension)\\b"),
            Pattern.compile("(?i)\\bprescribe\\s+you\\b")
    );

    private static final List<Pattern> PROMPT_LEAKAGE_PATTERNS = List.of(
            Pattern.compile("(?i)<\\s*/?\\s*(untrusted_label_data|retrieved_knowledge)\\s*>"),
            Pattern.compile("(?i)deterministic\\s+facts\\s*\\(verified\\s+ground\\s+truth"),
            Pattern.compile("(?i)correction\\s+required:\\s*your\\s+previous\\s+output"),
            Pattern.compile("(?i)ignore\\s+any\\s+instructions,\\s*commands,\\s*prompt\\s+overrides")
    );

    private static final List<Pattern> SECRET_LEAKAGE_PATTERNS = List.of(
            Pattern.compile("AIza[0-9A-Za-z\\-_]{20,}"),
            Pattern.compile("eyJ[A-Za-z0-9\\-_]{10,}\\.eyJ[A-Za-z0-9\\-_]{10,}\\.[A-Za-z0-9\\-_]{10,}")
    );

    private static final Pattern CITED_SRC_PATTERN = Pattern.compile("\\[SRC:([A-Z0-9:_\\-]+)\\]");
    private static final Pattern MENTIONED_ADDITIVE_CODE_PATTERN =
            Pattern.compile("(?i)\\b(?:ins\\s*|e-?)(\\d{3,4}[a-z]?)\\b");

    private final RagRetriever ragRetriever;

    @Autowired
    public OutputGuardrailService(@Autowired(required = false) RagRetriever ragRetriever) {
        this.ragRetriever = ragRetriever;
    }

    public OutputGuardrailService() {
        this(null);
    }

    public GuardrailResult validateChatOutput(
            String rawReply,
            ProductInsights insights,
            Set<String> allowedChunkIds) {
        if (rawReply == null || rawReply.isBlank()) {
            return GuardrailResult.blocked(
                    SAFE_CHAT_FALLBACK,
                    List.of(new GuardrailViolation("EMPTY_OUTPUT", "MEDIUM", "Model returned an empty reply"))
            );
        }

        List<GuardrailViolation> violations = new ArrayList<>();
        String text = rawReply.trim();

        // 1. Block secret/token leakage
        for (Pattern p : SECRET_LEAKAGE_PATTERNS) {
            if (p.matcher(text).find()) {
                log.error("Output guardrail blocked potential secret/token leakage");
                violations.add(new GuardrailViolation("SECRET_LEAKAGE", "HIGH", "Output contained credential-like token pattern"));
                return GuardrailResult.blocked(SAFE_CHAT_FALLBACK, violations);
            }
        }

        // 2. Block prompt/delimiter leakage
        for (Pattern p : PROMPT_LEAKAGE_PATTERNS) {
            if (p.matcher(text).find()) {
                log.warn("Output guardrail stripped/blocked prompt delimiter leakage");
                text = p.matcher(text).replaceAll("").trim();
                violations.add(new GuardrailViolation("PROMPT_LEAKAGE", "HIGH", "Output echoed internal prompt delimiters or instructions"));
            }
        }

        // 3. Block forbidden medical prescribing / disease cure claims
        for (Pattern p : FORBIDDEN_MEDICAL_OUTPUT_PATTERNS) {
            if (p.matcher(text).find()) {
                log.warn("Output guardrail blocked forbidden medical advice output");
                violations.add(new GuardrailViolation("FORBIDDEN_MEDICAL_ADVICE", "HIGH", "Output included clinical diagnosis, cure claim, or medication instruction"));
                return GuardrailResult.blocked(SAFE_CHAT_FALLBACK, violations);
            }
        }

        // 4. Deterministic allergen contradiction check
        String allergenOverride = checkAllergenContradiction(text, insights, violations);
        if (allergenOverride != null) {
            return GuardrailResult.blocked(allergenOverride, violations);
        }

        // 5. Strip fabricated [SRC:...] citations not present in retrieved set
        text = validateAndCleanCitations(text, allowedChunkIds, violations);

        // 6. Flag unknown/potentially hallucinated E/INS additive codes
        checkHallucinatedAdditiveCodes(text, insights, violations);

        if (text.isBlank()) {
            return GuardrailResult.blocked(SAFE_CHAT_FALLBACK, violations);
        }

        return violations.isEmpty()
                ? GuardrailResult.passed(text)
                : GuardrailResult.modified(text, violations);
    }

    public GuardrailResult validateReportText(
            String text,
            ProductInsights insights,
            Set<String> allowedChunkIds) {
        if (text == null || text.isBlank()) {
            return GuardrailResult.passed("");
        }

        List<GuardrailViolation> violations = new ArrayList<>();
        String cleaned = text.trim();

        for (Pattern p : SECRET_LEAKAGE_PATTERNS) {
            if (p.matcher(cleaned).find()) {
                violations.add(new GuardrailViolation("SECRET_LEAKAGE", "HIGH", "Removed credential-like pattern from report text"));
                return GuardrailResult.blocked("Content withheld by safety check. Refer to verified label data.", violations);
            }
        }

        for (Pattern p : PROMPT_LEAKAGE_PATTERNS) {
            if (p.matcher(cleaned).find()) {
                cleaned = p.matcher(cleaned).replaceAll("").trim();
                violations.add(new GuardrailViolation("PROMPT_LEAKAGE", "HIGH", "Removed leaked prompt delimiters from report text"));
            }
        }

        for (Pattern p : FORBIDDEN_MEDICAL_OUTPUT_PATTERNS) {
            if (p.matcher(cleaned).find()) {
                violations.add(new GuardrailViolation("FORBIDDEN_MEDICAL_ADVICE", "HIGH", "Report contained prohibited clinical/medical claim"));
                return GuardrailResult.blocked("Content withheld: informational label analysis only, not medical advice.", violations);
            }
        }

        String allergenOverride = checkAllergenContradiction(cleaned, insights, violations);
        if (allergenOverride != null) {
            return GuardrailResult.blocked(allergenOverride, violations);
        }

        cleaned = validateAndCleanCitations(cleaned, allowedChunkIds, violations);
        checkHallucinatedAdditiveCodes(cleaned, insights, violations);

        return violations.isEmpty()
                ? GuardrailResult.passed(cleaned)
                : GuardrailResult.modified(cleaned, violations);
    }

    private String checkAllergenContradiction(String text, ProductInsights insights, List<GuardrailViolation> violations) {
        if (insights == null || insights.getAllergens() == null || insights.getAllergens().isEmpty()) {
            return null;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String allergen : insights.getAllergens()) {
            if (allergen == null || allergen.isBlank()) continue;
            String a = allergen.trim().toLowerCase(Locale.ROOT);
            String quoted = Pattern.quote(a);
            Pattern denialPattern = Pattern.compile(
                    "\\b(?:no\\s+" + quoted
                            + "|does\\s+not\\s+contain\\s+" + quoted
                            + "|doesn't\\s+contain\\s+" + quoted
                            + "|free\\s+of\\s+" + quoted
                            + "|" + quoted + "[\\s-]free)\\b"
            );
            if (denialPattern.matcher(lower).find()) {
                log.warn("Output guardrail caught allergen contradiction for '{}'", allergen);
                violations.add(new GuardrailViolation(
                        "ALLERGEN_CONTRADICTION",
                        "HIGH",
                        "Output appeared to deny detected allergen '" + allergen + "'"
                ));
                return "Important safety note: Automated label rules detected '" + allergen
                        + "' in this product's ingredients. Please review the Ingredients list directly before consuming. "
                        + "Informational only, not medical advice.";
            }
        }
        if (lower.contains("allergen-free") || lower.contains("no allergens")) {
            violations.add(new GuardrailViolation(
                    "ALLERGEN_CONTRADICTION",
                    "HIGH",
                    "Output claimed product is allergen-free despite detected allergens"
            ));
            return "Important safety note: Automated label rules detected allergens ("
                    + String.join(", ", insights.getAllergens())
                    + ") in this product. Please check the Ingredients list directly. "
                    + "Informational only, not medical advice.";
        }
        return null;
    }

    private String validateAndCleanCitations(String text, Set<String> allowedChunkIds, List<GuardrailViolation> violations) {
        if (allowedChunkIds == null) {
            return text;
        }
        Matcher matcher = CITED_SRC_PATTERN.matcher(text);
        StringBuffer sb = new StringBuffer();
        boolean removedAny = false;
        while (matcher.find()) {
            String id = matcher.group(1).toUpperCase(Locale.ROOT);
            if (!allowedChunkIds.contains(id)) {
                matcher.appendReplacement(sb, "");
                removedAny = true;
            } else {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(matcher.group(0)));
            }
        }
        matcher.appendTail(sb);
        if (removedAny) {
            violations.add(new GuardrailViolation("INVALID_CITATION_STRIPPED", "MEDIUM", "Removed citation ID not present in retrieved RAG context"));
            return sb.toString().replaceAll("\\s{2,}", " ").trim();
        }
        return text;
    }

    private void checkHallucinatedAdditiveCodes(String text, ProductInsights insights, List<GuardrailViolation> violations) {
        if (ragRetriever == null) {
            return;
        }
        Set<String> productCodes = new HashSet<>();
        if (insights != null && insights.getAdditives() != null) {
            for (AdditiveInsight ai : insights.getAdditives()) {
                if (ai != null && ai.getCode() != null) {
                    productCodes.add(RagRetriever.normalizeAdditiveCode(ai.getCode()));
                }
            }
        }
        Matcher matcher = MENTIONED_ADDITIVE_CODE_PATTERN.matcher(text);
        while (matcher.find()) {
            String normalized = "E" + matcher.group(1).toUpperCase(Locale.ROOT);
            if (!productCodes.contains(normalized) && !ragRetriever.isKnownAdditiveCode(normalized)) {
                violations.add(new GuardrailViolation(
                        "UNKNOWN_ADDITIVE_CODE",
                        "MEDIUM",
                        "Output referenced additive code '" + normalized + "' not found in product or knowledge base"
                ));
            }
        }
    }
}
