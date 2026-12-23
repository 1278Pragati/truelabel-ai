package com.truelabelai.truelabel_ai.service;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface OcrService {
    String extractText(MultipartFile image);

    default String extractText(List<MultipartFile> images) {
        if (images == null || images.isEmpty()) {
            return extractText((MultipartFile) null);
        }
        return extractText(images.get(0));
    }
}