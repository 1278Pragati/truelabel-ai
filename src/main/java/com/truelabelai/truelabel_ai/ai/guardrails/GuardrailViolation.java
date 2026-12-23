package com.truelabelai.truelabel_ai.ai.guardrails;

public record GuardrailViolation(
        String code,
        String severity,
        String message
) {
}
