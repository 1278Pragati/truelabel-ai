package com.truelabelai.truelabel_ai.client;

import java.util.List;

public interface GeminiApiClient extends GeminiClient {
    record VisionImage(String mimeType, byte[] bytes) {}

    String generateContentWithVision(String prompt, String mimeType, byte[] imageBytes);

    default String generateContentWithVision(String prompt, List<VisionImage> images) {
        if (images == null || images.isEmpty()) {
            return generateContent(prompt);
        }
        VisionImage first = images.get(0);
        return generateContentWithVision(prompt, first.mimeType(), first.bytes());
    }

    String generateContent(String prompt);

    default String generateText(String prompt) {
        return generateContent(prompt);
    }
}
