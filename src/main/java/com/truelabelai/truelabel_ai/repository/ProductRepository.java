package com.truelabelai.truelabel_ai.repository;

import com.truelabelai.truelabel_ai.entity.Product;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {
    Optional<Product> findByContentHash(String contentHash);
    Optional<Product> findByBarcode(String barcode);
    Optional<Product> findBySourceUrl(String sourceUrl);
    List<Product> findByCategoryIgnoreCase(String category);
    List<Product> findByCategoryIgnoreCaseAndIdNot(String category, Long id);
    List<Product> findByCategoryNormalizedAndIdNot(String categoryNormalized, Long id, Pageable pageable);
    List<Product> findByCategoryNormalizedAndIdNot(String categoryNormalized, Long id);
}
