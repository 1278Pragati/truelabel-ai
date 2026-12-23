package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.response.AiReportResponse;

public interface AiReportService {
    AiReportResponse generate(Long productId, boolean force);

    default AiReportResponse generateReport(Long productId, boolean forceRegenerate) {
        return generate(productId, forceRegenerate);
    }

    AiReportResponse getReportByProductId(Long productId);
}
