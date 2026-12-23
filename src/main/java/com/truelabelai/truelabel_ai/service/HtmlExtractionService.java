package com.truelabelai.truelabel_ai.service;

import java.util.List;

public interface HtmlExtractionService {
    record ExtractedWebPage(String textContext, List<String> candidateImageUrls) {}

    String extractProductText(String html, String pageUrl);

    default ExtractedWebPage extractProductContext(String html, String pageUrl) {
        return new ExtractedWebPage(extractProductText(html, pageUrl), List.of());
    }
}
