package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.request.ProductChatRequest;
import com.truelabelai.truelabel_ai.dto.response.ProductChatResponse;

public interface ProductChatService {
    ProductChatResponse chat(Long productId, ProductChatRequest request);
}
