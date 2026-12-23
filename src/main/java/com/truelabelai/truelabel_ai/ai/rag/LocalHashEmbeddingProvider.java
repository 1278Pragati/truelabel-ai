package com.truelabelai.truelabel_ai.ai.rag;

import java.util.Locale;

/**
 * Fast, offline, zero-dependency dense vector embedder using signed feature hashing
 * over word tokens, word bigrams, and character 3/4-grams (L2-normalized).
 * Captures morphology, plurals, hyphenation variants, and minor spelling drift
 * without external API calls or cold-start failures.
 */
public class LocalHashEmbeddingProvider implements EmbeddingProvider {

    public static final int DEFAULT_DIMENSIONS = 384;

    private final int dimensions;

    public LocalHashEmbeddingProvider() {
        this(DEFAULT_DIMENSIONS);
    }

    public LocalHashEmbeddingProvider(int dimensions) {
        this.dimensions = Math.max(64, dimensions);
    }

    @Override
    public float[] embed(String text) {
        float[] vec = new float[dimensions];
        if (text == null || text.isBlank()) {
            return vec;
        }

        String normalized = text.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s-]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (normalized.isEmpty()) {
            return vec;
        }

        String[] words = normalized.split(" ");
        String prevWord = null;
        for (String raw : words) {
            String w = raw.replaceAll("^-+|-+$", "");
            if (w.length() < 2) {
                continue;
            }
            // Full word feature (highest weight)
            addFeature(vec, "w:" + w, 2.0f);
            // Simple stem/singular approximation for morphological matching
            if (w.length() > 4 && w.endsWith("ing")) {
                addFeature(vec, "s:" + w.substring(0, w.length() - 3), 1.4f);
            } else if (w.length() > 4 && w.endsWith("ed")) {
                addFeature(vec, "s:" + w.substring(0, w.length() - 2), 1.4f);
            } else if (w.length() > 4 && w.endsWith("s") && !w.endsWith("ss")) {
                addFeature(vec, "s:" + w.substring(0, w.length() - 1), 1.4f);
            }

            // Word bigram feature
            if (prevWord != null) {
                addFeature(vec, "bi:" + prevWord + "_" + w, 1.5f);
            }
            prevWord = w;

            // Character n-grams (captures spelling variants like fibre/fiber, colour/color, emulsify/emulsifier)
            String padded = "^" + w + "$";
            for (int i = 0; i <= padded.length() - 3; i++) {
                addFeature(vec, "c3:" + padded.substring(i, i + 3), 0.55f);
            }
            for (int i = 0; i <= padded.length() - 4; i++) {
                addFeature(vec, "c4:" + padded.substring(i, i + 4), 0.75f);
            }
        }

        // L2 normalize so dot product == cosine similarity
        double normSq = 0.0;
        for (float v : vec) {
            normSq += (double) v * v;
        }
        if (normSq > 0.0) {
            float invNorm = (float) (1.0 / Math.sqrt(normSq));
            for (int i = 0; i < vec.length; i++) {
                vec[i] *= invNorm;
            }
        }
        return vec;
    }

    @Override
    public String providerName() {
        return "local-subword-hash-" + dimensions;
    }

    @Override
    public boolean isExternal() {
        return false;
    }

    private void addFeature(float[] vec, String feature, float weight) {
        int h = fnv1a(feature);
        int idx = Math.floorMod(h, dimensions);
        float sign = ((h >>> 31) == 0) ? 1.0f : -1.0f;
        vec[idx] += sign * weight;
    }

    private int fnv1a(String input) {
        int hash = 0x811c9dc5;
        for (int i = 0; i < input.length(); i++) {
            hash ^= input.charAt(i);
            hash *= 0x01000193;
        }
        // Extra avalanche mixing for sign independence
        hash ^= (hash >>> 16);
        hash *= 0x7feb352d;
        hash ^= (hash >>> 15);
        return hash;
    }
}
