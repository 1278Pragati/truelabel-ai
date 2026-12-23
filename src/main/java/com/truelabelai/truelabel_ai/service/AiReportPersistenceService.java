package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.entity.AiReport;
import com.truelabelai.truelabel_ai.entity.Product;

import java.util.Optional;

public interface AiReportPersistenceService {

    Product findProductById(Long productId);

    Optional<AiReport> findReportByProductId(Long productId);

    AiReport saveReport(Long productId, String jsonToStore);
}
