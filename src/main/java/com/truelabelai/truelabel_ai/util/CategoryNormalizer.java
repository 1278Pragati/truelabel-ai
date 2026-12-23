package com.truelabelai.truelabel_ai.util;

import java.util.Locale;

public final class CategoryNormalizer {

    private CategoryNormalizer() {}

    /**
     * Normalizes a product category string:
     * - lowercase
     * - trim
     * - replace '-' and '_' with space
     * - strip "en:" prefix
     * - collapse multiple spaces
     * - singularise simple plurals
     */
    public static String normalize(String category) {
        if (category == null) {
            return null;
        }
        String cleaned = category.trim().toLowerCase(Locale.ROOT);
        if (cleaned.isEmpty()) {
            return null;
        }

        // Strip "en:" prefix from taxonomy tags
        if (cleaned.startsWith("en:")) {
            cleaned = cleaned.substring(3).trim();
        }

        // Replace '-' and '_' with space
        cleaned = cleaned.replace('-', ' ').replace('_', ' ');

        // Collapse whitespace
        cleaned = cleaned.replaceAll("\\s+", " ").trim();

        if (cleaned.isEmpty()) {
            return null;
        }

        // Singularise simple plurals for each word
        String[] words = cleaned.split(" ");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            if (i > 0) {
                sb.append(" ");
            }
            sb.append(singularize(words[i]));
        }

        return sb.toString();
    }

    private static String singularize(String word) {
        if (word == null || word.length() <= 2) {
            return word;
        }
        // Words ending in double-s or Latin endings should not be truncated
        if (word.endsWith("ss") || word.endsWith("us") || word.endsWith("is")) {
            return word;
        }
        // cookies -> cookie
        if (word.endsWith("cookies")) {
            return word.substring(0, word.length() - 1);
        }
        // candies -> candy, berries -> berry, pastries -> pastry
        if (word.endsWith("ies") && word.length() > 4) {
            return word.substring(0, word.length() - 3) + "y";
        }
        // cheeses -> cheese
        if (word.endsWith("ses")) {
            return word.substring(0, word.length() - 1);
        }
        // boxes -> box, dishes -> dish, sandwiches -> sandwich, buzzes -> buzz
        if (word.endsWith("xes") || word.endsWith("shes") || word.endsWith("ches") || word.endsWith("zes")) {
            return word.substring(0, word.length() - 2);
        }
        // simple plurals: cereals -> cereal, snacks -> snack, oats -> oat, bars -> bar, chips -> chip
        if (word.endsWith("s")) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }
}
