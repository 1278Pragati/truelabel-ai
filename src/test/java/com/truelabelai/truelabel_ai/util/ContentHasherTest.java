package com.truelabelai.truelabel_ai.util;

import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ContentHasherTest {

    @Test
    @DisplayName("ContentHasher returns null for unreadable scan with 'Unknown Product' and empty ingredients")
    void testReturnsNullForUnreadableScan() {
        assertNull(ContentHasher.hash("Unknown Product", Collections.emptyList(), null));
        assertNull(ContentHasher.hash("unknown product", null, null));
        assertNull(ContentHasher.hash("  UNKNOWN PRODUCT  ", Collections.emptyList(), Composition.builder().build()));
    }

    @Test
    @DisplayName("ContentHasher returns non-null SHA-256 for 'Unknown Product' if ingredients are present")
    void testReturnsHashForUnknownProductWithIngredients() {
        List<Ingredient> ingredients = List.of(Ingredient.builder().name("Sugar").orderIndex(1).build());
        String hash = ContentHasher.hash("Unknown Product", ingredients, null);
        assertNotNull(hash);
        assertEquals(64, hash.length());
    }

    @Test
    @DisplayName("ContentHasher returns deterministic SHA-256 hex string")
    void testGeneratesDeterministicHash() {
        List<Ingredient> ingredients = List.of(
                Ingredient.builder().name("Rolled Oats").orderIndex(1).build(),
                Ingredient.builder().name("Chia Seeds").orderIndex(2).build()
        );
        Composition comp = Composition.builder().energyKcal(150.0).sodiumMg(5.0).build();

        String hash1 = ContentHasher.hash("Granola Crunch #1!", ingredients, comp);
        String hash2 = ContentHasher.hash("granola crunch 1", ingredients, comp);

        assertNotNull(hash1);
        assertEquals(64, hash1.length());
        assertEquals(hash1, hash2, "Alphanumeric lowercase normalization should produce identical hashes");
    }

    @Test
    @DisplayName("Unicode Devanagari names are preserved and do not collapse to empty string or collide")
    void testUnicodeDevanagariNames() {
        List<Ingredient> ingredients = List.of(Ingredient.builder().name("बेसन").orderIndex(1).build());
        Composition comp = Composition.builder().energyKcal(500.0).build();

        String hash1 = ContentHasher.hash("हल्दीराम भुजिया #1", ingredients, comp);
        String hash2 = ContentHasher.hash("हल्दीराम भुजिया 1", ingredients, comp);
        String hashDifferent = ContentHasher.hash("पारले-जी", ingredients, comp);

        assertNotNull(hash1);
        assertEquals(64, hash1.length());
        assertEquals(hash1, hash2, "Devanagari text with different punctuation/whitespace should normalize identically");
        assertNotEquals(hash1, hashDifferent, "Different Devanagari product names must not collide");
    }

    @Test
    @DisplayName("Serving size and total sugar are included in hashed content to prevent collisions")
    void testServingSizeAndTotalSugarIncludedInHash() {
        List<Ingredient> ingredients = List.of(Ingredient.builder().name("Oats").orderIndex(1).build());
        Composition comp1 = Composition.builder().servingSize("30g").totalSugarG(5.0).energyKcal(150.0).build();
        Composition comp2 = Composition.builder().servingSize("50g").totalSugarG(5.0).energyKcal(150.0).build();
        Composition comp3 = Composition.builder().servingSize("30g").totalSugarG(15.0).energyKcal(150.0).build();

        String hash1 = ContentHasher.hash("Cereal", ingredients, comp1);
        String hash2 = ContentHasher.hash("Cereal", ingredients, comp2);
        String hash3 = ContentHasher.hash("Cereal", ingredients, comp3);

        assertNotEquals(hash1, hash2, "Different servingSize must produce different hashes");
        assertNotEquals(hash1, hash3, "Different totalSugarG must produce different hashes");
    }

    @Test
    @DisplayName("Ingredient names are trimmed and lowercased")
    void testIngredientNamesTrimmedAndLowercased() {
        List<Ingredient> ing1 = List.of(Ingredient.builder().name("  Whole Grain OATS  ").orderIndex(1).build());
        List<Ingredient> ing2 = List.of(Ingredient.builder().name("whole grain oats").orderIndex(1).build());

        String hash1 = ContentHasher.hash("Oats", ing1, null);
        String hash2 = ContentHasher.hash("Oats", ing2, null);

        assertEquals(hash1, hash2, "Cased or whitespace-padded ingredients must hash identically");
    }
}
