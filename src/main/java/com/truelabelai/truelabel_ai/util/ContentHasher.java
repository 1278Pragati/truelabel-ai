package com.truelabelai.truelabel_ai.util;

import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public final class ContentHasher {

    private ContentHasher() {
    }

    public static String hash(String productName, List<Ingredient> ingredients, Composition composition) {
        if ((productName == null || productName.trim().isEmpty() || "unknown product".equalsIgnoreCase(productName.trim()))
                && (ingredients == null || ingredients.isEmpty())) {
            return null;
        }

        String cleanName = "";
        if (productName != null) {
            String nfkc = Normalizer.normalize(productName, Normalizer.Form.NFKC);
            cleanName = nfkc.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
        }

        String ingredientNames = "";
        if (ingredients != null && !ingredients.isEmpty()) {
            ingredientNames = ingredients.stream()
                    .sorted(Comparator.comparing(Ingredient::getOrderIndex, Comparator.nullsLast(Comparator.naturalOrder())))
                    .map(ing -> ing.getName() != null ? ing.getName().trim().toLowerCase(Locale.ROOT) : "")
                    .collect(Collectors.joining(","));
        }

        String servingSize = composition != null && composition.getServingSize() != null
                ? composition.getServingSize().trim().toLowerCase(Locale.ROOT)
                : null;
        Object energyKcal = composition != null ? composition.getEnergyKcal() : null;
        Object totalSugarG = composition != null ? composition.getTotalSugarG() : null;
        Object sodiumMg = composition != null ? composition.getSodiumMg() : null;

        String rawContent = cleanName + "|" + ingredientNames + "|" + servingSize + "|" + energyKcal + "|" + totalSugarG + "|" + sodiumMg;

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(rawContent.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hashBytes) {
                hexString.append(String.format("%02x", b));
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }
}
