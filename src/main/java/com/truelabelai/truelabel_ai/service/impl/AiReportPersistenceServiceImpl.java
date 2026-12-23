package com.truelabelai.truelabel_ai.service.impl;

import com.truelabelai.truelabel_ai.entity.AiReport;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.repository.AiReportRepository;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.service.AiReportPersistenceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiReportPersistenceServiceImpl implements AiReportPersistenceService {

    private final ProductRepository productRepository;
    private final AiReportRepository aiReportRepository;

    @Override
    @Transactional(readOnly = true)
    public Product findProductById(Long productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + productId));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AiReport> findReportByProductId(Long productId) {
        return aiReportRepository.findByProductId(productId);
    }

    @Override
    @Transactional
    public AiReport saveReport(Long productId, String jsonToStore) {
        Product product = findProductById(productId);
        Optional<AiReport> existingReportOpt = aiReportRepository.findByProductId(productId);

        AiReport reportEntity;
        if (existingReportOpt.isPresent()) {
            reportEntity = existingReportOpt.get();
            reportEntity.setReport(jsonToStore);
        } else {
            reportEntity = AiReport.builder()
                    .product(product)
                    .report(jsonToStore)
                    .build();
        }

        return aiReportRepository.save(reportEntity);
    }
}
