package com.truelabelai.truelabel_ai.ai.guardrails;

import java.util.List;

public record GuardrailResult(
        GuardrailStatus status,
        String sanitizedText,
        List<GuardrailViolation> violations,
        boolean blocked
) {
    public List<String> flagCodes() {
        return violations == null ? List.of() : violations.stream().map(GuardrailViolation::code).distinct().toList();
    }

    public static GuardrailResult passed(String text) {
        return new GuardrailResult(GuardrailStatus.PASSED, text, List.of(), false);
    }

    public static GuardrailResult modified(String text, List<GuardrailViolation> violations) {
        return new GuardrailResult(GuardrailStatus.MODIFIED, text, violations, false);
    }

    public static GuardrailResult blocked(String safeFallback, List<GuardrailViolation> violations) {
        return new GuardrailResult(GuardrailStatus.BLOCKED, safeFallback, violations, true);
    }
}
