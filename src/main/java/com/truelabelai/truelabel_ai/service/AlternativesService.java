package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.response.ProductAlternativesResponse;

public interface AlternativesService {
    ProductAlternativesResponse getAlternatives(Long productId, Integer limit);
}
