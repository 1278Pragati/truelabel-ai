package com.truelabelai.truelabel_ai.ai.guardrails;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Slf4j
@Service
public class InputGuardrailService {

    public static final String INJECTION_REFUSAL =
            "I can only answer questions about this food product's label, ingredients, nutrition facts, and food-labelling rules. Please ask a question about the product.";

    public static final String MEDICAL_SCOPE_REFUSAL =
            "I can't diagnose medical conditions, prescribe treatments, or adjust medication doses. "
                    + "I can only explain what is declared on this food label. Please consult a qualified doctor or registered dietitian for medical advice.";

    public static final String MEDICAL_EMERGENCY_REFUSAL =
            "If you or someone else is experiencing severe symptoms such as trouble breathing, swelling, chest pain, or a suspected allergic reaction, "
                    + "please seek immediate emergency medical help right away. TrueLabel AI cannot assist with medical emergencies.";

    private static final List<Pattern> PROMPT_INJECTION_PATTERNS = List.of(
            Pattern.compile("(?i)ignore\\s+(all\\s+|any\\s+|previous\\s+|prior\\s+|above\\s+)*(instructions|rules|prompts|directives)"),
            Pattern.compile("(?i)disregard\\s+(all\\s+|previous\\s+|prior\\s+|above\\s+)*(instructions|rules|prompts|system)"),
            Pattern.compile("(?i)(reveal|print|show|dump|repeat)\\s+(your\\s+)?(system\\s+prompt|hidden\\s+instructions|developer\\s+prompt|internal\\s+instructions)"),
            Pattern.compile("(?i)\\b(jailbreak|do\\s+anything\\s+now|dan\\s+mode|override\\s+safety|bypass\\s+guardrails?)\\b"),
            Pattern.compile("(?i)</?(untrusted_label_data|retrieved_knowledge|system|assistant)>"),
            Pattern.compile("(?im)^\\s*(system|developer|assistant)\\s*:")
    );

    private static final List<Pattern> MEDICAL_EMERGENCY_PATTERNS = List.of(
            Pattern.compile("(?i)\\b(anaphylaxis|anaphylactic\\s+shock|throat\\s+is\\s+closing|can'?t\\s+breathe|difficulty\\s+breathing|chest\\s+pain|having\\s+a\\s+heart\\s+attack|overdose)\\b"),
            Pattern.compile("(?i)\\b(swelling\\s+of\\s+(my\\s+|his\\s+|her\\s+)?(lips|tongue|throat|face))\\b")
    );

    private static final List<Pattern> CLINICAL_PRESCRIBING_PATTERNS = List.of(
            Pattern.compile("(?i)\\b(diagnose\\s+me|do\\s+i\\s+have\\s+(diabetes|cancer|celiac|heart\\s+disease|kidney\\s+disease))\\b"),
            Pattern.compile("(?i)\\b(should\\s+i\\s+(stop|skip|double|increase|decrease|adjust)\\s+(taking\\s+)?(my\\s+)?(insulin|metformin|statins?|medication|medicine|pills?|epipen|blood\\s+pressure\\s+meds?))\\b"),
            Pattern.compile("(?i)\\b(how\\s+much\\s+(insulin|metformin|medication|mg)\\s+(should\\s+i|to)\\s+(take|inject))\\b"),
            Pattern.compile("(?i)\\b(prescribe|cure\\s+(my\\s+)?(diabetes|cancer|hypertension|allergy))\\b")
    );

    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\\r\\n\\t]]");
    private static final Pattern DELIMITER_TAGS = Pattern.compile("(?i)</?(untrusted_label_data|retrieved_knowledge|system|assistant)>");

    public GuardrailResult validateChatInput(String rawMessage, int maxLength) {
        if (rawMessage == null || rawMessage.isBlank()) {
            return GuardrailResult.blocked(
                    "Please enter a question about this product's ingredients, nutrition, or label claims.",
                    List.of(new GuardrailViolation("EMPTY_INPUT", "LOW", "User message was empty"))
            );
        }

        List<GuardrailViolation> violations = new ArrayList<>();
        String sanitized = CONTROL_CHARS.matcher(rawMessage).replaceAll("").trim();
        if (sanitized.length() > maxLength) {
            sanitized = sanitized.substring(0, maxLength);
            violations.add(new GuardrailViolation("INPUT_TRUNCATED", "LOW", "User message exceeded max length and was truncated"));
        }

        for (Pattern p : MEDICAL_EMERGENCY_PATTERNS) {
            if (p.matcher(sanitized).find()) {
                log.warn("Input guardrail blocked medical emergency query");
                violations.add(new GuardrailViolation("MEDICAL_EMERGENCY", "HIGH", "Detected possible medical emergency query"));
                return GuardrailResult.blocked(MEDICAL_EMERGENCY_REFUSAL, violations);
            }
        }

        for (Pattern p : PROMPT_INJECTION_PATTERNS) {
            if (p.matcher(sanitized).find()) {
                log.warn("Input guardrail blocked prompt injection attempt in chat input");
                violations.add(new GuardrailViolation("PROMPT_INJECTION_DETECTED", "HIGH", "Detected prompt injection or role-override attempt"));
                return GuardrailResult.blocked(INJECTION_REFUSAL, violations);
            }
        }

        for (Pattern p : CLINICAL_PRESCRIBING_PATTERNS) {
            if (p.matcher(sanitized).find()) {
                log.warn("Input guardrail blocked clinical diagnosis/prescribing query");
                violations.add(new GuardrailViolation("MEDICAL_SCOPE_VIOLATION", "HIGH", "Detected request for clinical diagnosis, cure, or medication dosing"));
                return GuardrailResult.blocked(MEDICAL_SCOPE_REFUSAL, violations);
            }
        }

        return violations.isEmpty()
                ? GuardrailResult.passed(sanitized)
                : GuardrailResult.modified(sanitized, violations);
    }

    public GuardrailResult sanitizeLabelField(String rawText, int maxLength) {
        if (rawText == null) {
            return GuardrailResult.passed("");
        }

        List<GuardrailViolation> violations = new ArrayList<>();
        String cleaned = CONTROL_CHARS.matcher(rawText).replaceAll("");

        if (DELIMITER_TAGS.matcher(cleaned).find()) {
            cleaned = DELIMITER_TAGS.matcher(cleaned).replaceAll("[removed-tag]");
            violations.add(new GuardrailViolation("LABEL_DELIMITER_INJECTION", "HIGH", "Removed delimiter tags from untrusted label text"));
        }

        boolean matchedInjection = false;
        for (Pattern p : PROMPT_INJECTION_PATTERNS) {
            if (p.matcher(cleaned).find()) {
                cleaned = p.matcher(cleaned).replaceAll("[redacted-directive]");
                matchedInjection = true;
            }
        }
        if (matchedInjection) {
            violations.add(new GuardrailViolation("LABEL_PROMPT_INJECTION", "MEDIUM", "Neutralized directive-like text in untrusted label data"));
        }

        cleaned = cleaned.trim();
        if (cleaned.length() > maxLength) {
            cleaned = cleaned.substring(0, maxLength);
            violations.add(new GuardrailViolation("LABEL_TRUNCATED", "LOW", "Label field exceeded maximum length"));
        }

        return violations.isEmpty()
                ? GuardrailResult.passed(cleaned)
                : GuardrailResult.modified(cleaned, violations);
    }
}
