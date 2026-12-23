package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;

import java.util.List;
import java.util.Optional;

public interface ProductPersistenceService {

    record PersistedProduct(Product product, boolean isNew) {}

    Optional<Product> findByBarcode(String barcode);

    Optional<Product> findBySourceUrl(String sourceUrl);

    Optional<Product> findByContentHash(String contentHash);

    PersistedProduct persistImageProduct(Product product, String contentHash);

    PersistedProduct persistBarcodeProduct(Product product, String barcode, String contentHash);

    PersistedProduct persistBarcodeLabelImage(
            String barcode,
            String productName,
            String rawOcrText,
            List<Ingredient> ingredients,
            List<Claim> claims,
            Composition composition,
            List<String> mayContain,
            String category,
            String contentHash
    );

    PersistedProduct persistUrlProduct(String normalizedUrl, String contentHash, Product product);

    Product supplementProduct(
            Long productId,
            String productName,
            String rawOcrText,
            List<Ingredient> ingredients,
            List<Claim> claims,
            Composition composition,
            List<String> mayContain,
            String category
    );
}
