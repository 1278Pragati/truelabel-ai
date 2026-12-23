package com.truelabelai.truelabel_ai.service.impl;

import com.truelabelai.truelabel_ai.dto.response.DataCompleteness;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.repository.AiReportRepository;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.service.NutritionNormalizer;
import com.truelabelai.truelabel_ai.service.ProductPersistenceService;
import com.truelabelai.truelabel_ai.util.ContentHasher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProductPersistenceServiceImpl implements ProductPersistenceService {

    private final ProductRepository productRepository;
    private final AiReportRepository aiReportRepository;
    private final NutritionNormalizer nutritionNormalizer = new NutritionNormalizer();

    @Override
    @Transactional(readOnly = true)
    public Optional<Product> findByBarcode(String barcode) {
        return productRepository.findByBarcode(barcode);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Product> findBySourceUrl(String sourceUrl) {
        return productRepository.findBySourceUrl(sourceUrl);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Product> findByContentHash(String contentHash) {
        return productRepository.findByContentHash(contentHash);
    }

    @Override
    @Transactional
    public PersistedProduct persistImageProduct(Product product, String contentHash) {
        if (contentHash != null) {
            Optional<Product> existingOpt = productRepository.findByContentHash(contentHash);
            if (existingOpt.isPresent()) {
                return new PersistedProduct(existingOpt.get(), false);
            }
        }

        try {
            Product savedProduct = productRepository.saveAndFlush(product);
            return new PersistedProduct(savedProduct, true);
        } catch (DataIntegrityViolationException e) {
            if (contentHash != null) {
                Product existing = productRepository.findByContentHash(contentHash)
                        .orElseThrow(() -> e);
                return new PersistedProduct(existing, false);
            }
            throw e;
        }
    }

    @Override
    @Transactional
    public PersistedProduct persistBarcodeProduct(Product product, String barcode, String contentHash) {
        Optional<Product> existingByBc = productRepository.findByBarcode(barcode);
        if (existingByBc.isPresent()) {
            return new PersistedProduct(existingByBc.get(), false);
        }

        if (contentHash != null) {
            Optional<Product> existingByHash = productRepository.findByContentHash(contentHash);
            if (existingByHash.isPresent()) {
                return new PersistedProduct(existingByHash.get(), false);
            }
        }

        try {
            Product savedProduct = productRepository.saveAndFlush(product);
            return new PersistedProduct(savedProduct, true);
        } catch (DataIntegrityViolationException e) {
            Optional<Product> raceBc = productRepository.findByBarcode(barcode);
            if (raceBc.isPresent()) {
                return new PersistedProduct(raceBc.get(), false);
            }
            if (contentHash != null) {
                Optional<Product> raceHash = productRepository.findByContentHash(contentHash);
                if (raceHash.isPresent()) {
                    return new PersistedProduct(raceHash.get(), false);
                }
            }
            throw e;
        }
    }

    @Override
    @Transactional
    public PersistedProduct persistBarcodeLabelImage(
            String barcode,
            String productName,
            String rawOcrText,
            List<Ingredient> ingredients,
            List<Claim> claims,
            Composition composition,
            List<String> mayContain,
            String category,
            String contentHash) {

        Optional<Product> existingBarcodeProductOpt = productRepository.findByBarcode(barcode);
        if (existingBarcodeProductOpt.isPresent()) {
            Product existing = existingBarcodeProductOpt.get();
            if (DataCompleteness.isComplete(existing)) {
                return new PersistedProduct(existing, false);
            }
            // Partial product merge
            mergePartialProduct(existing, productName, rawOcrText, ingredients, claims, composition, mayContain, category);
            String mergedHash = ContentHasher.hash(existing.getProductName(), existing.getIngredients(), existing.getComposition());
            existing.setContentHash(mergedHash);

            aiReportRepository.deleteByProductId(existing.getId());
            Product saved = productRepository.save(existing);
            return new PersistedProduct(saved, false);
        }

        if (contentHash != null) {
            Optional<Product> hashMatchOpt = productRepository.findByContentHash(contentHash);
            if (hashMatchOpt.isPresent()) {
                Product hashMatch = hashMatchOpt.get();
                if (hashMatch.getBarcode() == null || hashMatch.getBarcode().isBlank()) {
                    hashMatch.setBarcode(barcode);
                    Product saved = productRepository.save(hashMatch);
                    return new PersistedProduct(saved, false);
                }
            }
        }

        Product newProduct = Product.builder()
                .productName(productName)
                .inputType(InputType.IMAGE)
                .barcode(barcode)
                .contentHash(contentHash)
                .rawOcrText(rawOcrText)
                .ingredients(ingredients)
                .claims(claims)
                .composition(composition)
                .mayContain(mayContain)
                .category(category)
                .categoryNormalized(com.truelabelai.truelabel_ai.util.CategoryNormalizer.normalize(category))
                .build();

        try {
            Product savedProduct = productRepository.saveAndFlush(newProduct);
            return new PersistedProduct(savedProduct, true);
        } catch (DataIntegrityViolationException e) {
            Optional<Product> existingByBc = productRepository.findByBarcode(barcode);
            if (existingByBc.isPresent()) {
                return new PersistedProduct(existingByBc.get(), false);
            }
            if (contentHash != null) {
                Optional<Product> existingByHash = productRepository.findByContentHash(contentHash);
                if (existingByHash.isPresent()) {
                    return new PersistedProduct(existingByHash.get(), false);
                }
            }
            throw e;
        }
    }

    @Override
    @Transactional
    public PersistedProduct persistUrlProduct(String normalizedUrl, String contentHash, Product product) {
        if (normalizedUrl != null) {
            Optional<Product> existingUrlProduct = productRepository.findBySourceUrl(normalizedUrl);
            if (existingUrlProduct.isPresent()) {
                return new PersistedProduct(existingUrlProduct.get(), false);
            }
        }
        if (contentHash != null) {
            Optional<Product> existingOpt = productRepository.findByContentHash(contentHash);
            if (existingOpt.isPresent()) {
                return new PersistedProduct(existingOpt.get(), false);
            }
        }

        try {
            Product savedProduct = productRepository.saveAndFlush(product);
            return new PersistedProduct(savedProduct, true);
        } catch (DataIntegrityViolationException e) {
            if (normalizedUrl != null) {
                Optional<Product> existingByUrl = productRepository.findBySourceUrl(normalizedUrl);
                if (existingByUrl.isPresent()) {
                    return new PersistedProduct(existingByUrl.get(), false);
                }
            }
            if (contentHash != null) {
                Optional<Product> existingByHash = productRepository.findByContentHash(contentHash);
                if (existingByHash.isPresent()) {
                    return new PersistedProduct(existingByHash.get(), false);
                }
            }
            throw e;
        }
    }

    @Override
    @Transactional
    public Product supplementProduct(
            Long productId,
            String productName,
            String rawOcrText,
            List<Ingredient> ingredients,
            List<Claim> claims,
            Composition composition,
            List<String> mayContain,
            String category) {
        Product existing = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + productId));

        mergePartialProduct(existing, productName, rawOcrText, ingredients, claims, composition, mayContain, category);

        String mergedHash = ContentHasher.hash(existing.getProductName(), existing.getIngredients(), existing.getComposition());
        if (mergedHash != null) {
            Optional<Product> collision = productRepository.findByContentHash(mergedHash);
            if (collision.isPresent() && !collision.get().getId().equals(productId)) {
                existing.setContentHash(null);
            } else {
                existing.setContentHash(mergedHash);
            }
        } else {
            existing.setContentHash(null);
        }

        aiReportRepository.deleteByProductId(existing.getId());
        return productRepository.save(existing);
    }

    private void mergePartialProduct(Product existing, String extractedName, String extractedRawOcrText,
                                     List<Ingredient> extractedIngredients, List<Claim> extractedClaims,
                                     Composition extractedComposition, List<String> extractedMayContain,
                                     String extractedCategory) {
        if (shouldUpgradeProductName(existing.getProductName(), extractedName)) {
            existing.setProductName(extractedName.trim());
        }

        if ((existing.getCategory() == null || existing.getCategory().trim().isEmpty())
                && extractedCategory != null && !extractedCategory.trim().isEmpty()) {
            existing.setCategory(extractedCategory);
            existing.setCategoryNormalized(com.truelabelai.truelabel_ai.util.CategoryNormalizer.normalize(extractedCategory));
        }

        if (extractedRawOcrText != null && !extractedRawOcrText.trim().isEmpty()) {
            if (existing.getRawOcrText() == null || existing.getRawOcrText().trim().isEmpty()) {
                existing.setRawOcrText(extractedRawOcrText);
            } else if (!existing.getRawOcrText().contains(extractedRawOcrText)) {
                existing.setRawOcrText(existing.getRawOcrText() + "\n\n--- SUPPLEMENTAL LABEL DATA ---\n" + extractedRawOcrText);
            }
        }

        if ((existing.getIngredients() == null || existing.getIngredients().isEmpty())
                && extractedIngredients != null && !extractedIngredients.isEmpty()) {
            existing.setIngredients(extractedIngredients);
        }

        if (extractedClaims != null && !extractedClaims.isEmpty()) {
            Map<String, Claim> mergedClaims = new LinkedHashMap<>();
            if (existing.getClaims() != null) {
                for (Claim c : existing.getClaims()) {
                    if (c != null && c.getText() != null && !c.getText().isBlank()) {
                        mergedClaims.putIfAbsent(c.getText().trim().toLowerCase(Locale.ROOT), c);
                    }
                }
            }
            for (Claim c : extractedClaims) {
                if (c != null && c.getText() != null && !c.getText().isBlank()) {
                    mergedClaims.putIfAbsent(c.getText().trim().toLowerCase(Locale.ROOT), c);
                }
            }
            existing.setClaims(new ArrayList<>(mergedClaims.values()));
        }

        if (extractedMayContain != null && !extractedMayContain.isEmpty()) {
            Map<String, String> mergedMayContain = new LinkedHashMap<>();
            if (existing.getMayContain() != null) {
                for (String m : existing.getMayContain()) {
                    if (m != null && !m.isBlank()) {
                        mergedMayContain.putIfAbsent(m.trim().toLowerCase(Locale.ROOT), m.trim());
                    }
                }
            }
            for (String m : extractedMayContain) {
                if (m != null && !m.isBlank()) {
                    mergedMayContain.putIfAbsent(m.trim().toLowerCase(Locale.ROOT), m.trim());
                }
            }
            existing.setMayContain(new ArrayList<>(mergedMayContain.values()));
        }

        if (existing.getComposition() == null) {
            existing.setComposition(extractedComposition);
        } else if (extractedComposition != null) {
            Composition ec = existing.getComposition();
            if (ec.getAdditionalNutrients() == null) {
                ec.setAdditionalNutrients(new HashMap<>());
            }

            boolean existingIsPer100g = isPer100g(ec);
            boolean extractedIsPer100g = isPer100g(extractedComposition);

            if (existingIsPer100g == extractedIsPer100g) {
                mergeNutrients(ec, extractedComposition);
            } else if (existingIsPer100g && !extractedIsPer100g) {
                Double grams = nutritionNormalizer.parseServingGrams(extractedComposition.getServingSize());
                if (grams != null && grams > 0.0) {
                    double factor = 100.0 / grams;
                    mergeNutrients(ec, scaleComposition(extractedComposition, factor));
                } else {
                    ec.getAdditionalNutrients().put("merge_note",
                            "Skipped merging per-serving nutrients into per-100g product: unparseable serving size");
                }
            } else {
                Double grams = nutritionNormalizer.parseServingGrams(ec.getServingSize());
                if (grams != null && grams > 0.0) {
                    double factor = grams / 100.0;
                    mergeNutrients(ec, scaleComposition(extractedComposition, factor));
                } else {
                    ec.getAdditionalNutrients().put("merge_note",
                            "Skipped merging per-100g nutrients into per-serving product: unparseable serving size");
                }
            }

            if (ec.getServingSize() == null) ec.setServingSize(extractedComposition.getServingSize());
            if (ec.getServingsPerPackage() == null) ec.setServingsPerPackage(extractedComposition.getServingsPerPackage());

            if (extractedComposition.getAdditionalNutrients() != null) {
                extractedComposition.getAdditionalNutrients().forEach((k, v) -> {
                    if (!"basis".equalsIgnoreCase(k)) {
                        ec.getAdditionalNutrients().putIfAbsent(k, v);
                    }
                });
            }
        }
    }

    private boolean shouldUpgradeProductName(String existingName, String extractedName) {
        if (extractedName == null || extractedName.isBlank()
                || "Unknown Product".equalsIgnoreCase(extractedName.trim())) {
            return false;
        }
        if (existingName == null || existingName.isBlank()
                || "Unknown Product".equalsIgnoreCase(existingName.trim())) {
            return true;
        }
        String existingTrimmed = existingName.trim();
        String extractedTrimmed = extractedName.trim();
        // Upgrade generic single-word names like "Cookie" or "Snack" when the new photo provides a fuller brand/product name
        boolean existingIsSingleWord = !existingTrimmed.contains(" ");
        boolean extractedIsMultiWord = extractedTrimmed.contains(" ");
        return existingIsSingleWord && extractedIsMultiWord
                && extractedTrimmed.length() > existingTrimmed.length() + 3;
    }

    private boolean isPer100g(Composition c) {
        if (c == null || c.getAdditionalNutrients() == null) return false;
        String basis = c.getAdditionalNutrients().get("basis");
        return basis != null && "per 100g".equalsIgnoreCase(basis.trim());
    }

    private void mergeNutrients(Composition target, Composition source) {
        if (source == null) return;
        if (target.getEnergyKcal() == null) target.setEnergyKcal(source.getEnergyKcal());
        if (target.getProteinG() == null) target.setProteinG(source.getProteinG());
        if (target.getCarbohydratesG() == null) target.setCarbohydratesG(source.getCarbohydratesG());
        if (target.getTotalSugarG() == null) target.setTotalSugarG(source.getTotalSugarG());
        if (target.getAddedSugarG() == null) target.setAddedSugarG(source.getAddedSugarG());
        if (target.getTotalFatG() == null) target.setTotalFatG(source.getTotalFatG());
        if (target.getSaturatedFatG() == null) target.setSaturatedFatG(source.getSaturatedFatG());
        if (target.getTransFatG() == null) target.setTransFatG(source.getTransFatG());
        if (target.getFibreG() == null) target.setFibreG(source.getFibreG());
        if (target.getSodiumMg() == null) target.setSodiumMg(source.getSodiumMg());
    }

    private Composition scaleComposition(Composition src, double factor) {
        if (src == null) return null;
        return Composition.builder()
                .energyKcal(scaleVal(src.getEnergyKcal(), factor))
                .proteinG(scaleVal(src.getProteinG(), factor))
                .carbohydratesG(scaleVal(src.getCarbohydratesG(), factor))
                .totalSugarG(scaleVal(src.getTotalSugarG(), factor))
                .addedSugarG(scaleVal(src.getAddedSugarG(), factor))
                .totalFatG(scaleVal(src.getTotalFatG(), factor))
                .saturatedFatG(scaleVal(src.getSaturatedFatG(), factor))
                .transFatG(scaleVal(src.getTransFatG(), factor))
                .fibreG(scaleVal(src.getFibreG(), factor))
                .sodiumMg(scaleVal(src.getSodiumMg(), factor))
                .build();
    }

    private Double scaleVal(Double val, double factor) {
        if (val == null) return null;
        return BigDecimal.valueOf(val * factor)
                .setScale(1, RoundingMode.HALF_UP)
                .doubleValue();
    }
}
