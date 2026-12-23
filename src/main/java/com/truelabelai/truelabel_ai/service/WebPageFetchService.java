package com.truelabelai.truelabel_ai.service;

import java.util.Optional;

public interface WebPageFetchService {
    record FetchedImage(String mimeType, byte[] bytes) {}

    String fetchHtml(String url);

    default Optional<String> fetchJson(String jsonUrl) {
        return Optional.empty();
    }

    default Optional<FetchedImage> fetchImage(String imageUrl) {
        return Optional.empty();
    }
}
