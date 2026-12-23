package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.entity.Product;

import java.util.Set;

public interface InsightsService {
    ProductInsights analyze(Product product);

    Set<String> getAllergenCategories();

    boolean isValidAllergenCategory(String category);

    String getCanonicalAllergenCategory(String category);
}
