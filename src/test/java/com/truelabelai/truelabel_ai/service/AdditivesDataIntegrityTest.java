package com.truelabelai.truelabel_ai.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.response.AdditiveInsight;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class AdditivesDataIntegrityTest {

    private List<AdditiveInsight> additives;
    private Map<String, List<String>> allergens;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @BeforeEach
    void setUp() throws Exception {
        ClassPathResource additivesResource = new ClassPathResource("data/additives.json");
        try (InputStream is = additivesResource.getInputStream()) {
            additives = objectMapper.readValue(is, new TypeReference<>() {});
        }

        ClassPathResource allergensResource = new ClassPathResource("data/allergens.json");
        try (InputStream is = allergensResource.getInputStream()) {
            allergens = objectMapper.readValue(is, new TypeReference<>() {});
        }
    }

    @Test
    @DisplayName("additives.json has at least 250 additives")
    void testAdditivesCountAtLeast250() {
        assertNotNull(additives, "additives list must not be null");
        assertTrue(additives.size() >= 250,
                String.format("Expected at least 250 additives, found %d", additives.size()));
    }

    @Test
    @DisplayName("No duplicate additive codes")
    void testNoDuplicateCodes() {
        Set<String> seenCodes = new HashSet<>();
        for (AdditiveInsight additive : additives) {
            assertNotNull(additive.getCode(), "Additive code cannot be null");
            String upperCode = additive.getCode().trim().toUpperCase();
            assertFalse(seenCodes.contains(upperCode),
                    "Duplicate additive code detected: " + additive.getCode());
            seenCodes.add(upperCode);
        }
        assertEquals(additives.size(), seenCodes.size(), "Code count must match additive count");
    }

    @Test
    @DisplayName("No empty required fields in additives (code, name, concern, note)")
    void testNoEmptyRequiredFields() {
        for (AdditiveInsight additive : additives) {
            assertNotNull(additive.getCode(), "code must not be null");
            assertFalse(additive.getCode().trim().isBlank(), "code must not be blank");

            assertNotNull(additive.getName(), "name must not be null for " + additive.getCode());
            assertFalse(additive.getName().trim().isBlank(), "name must not be blank for " + additive.getCode());

            assertNotNull(additive.getConcern(), "concern must not be null for " + additive.getCode());
            assertFalse(additive.getConcern().trim().isBlank(), "concern must not be blank for " + additive.getCode());

            assertNotNull(additive.getNote(), "note must not be null for " + additive.getCode());
            assertFalse(additive.getNote().trim().isBlank(), "note must not be blank for " + additive.getCode());

            assertNotNull(additive.getSource(), "source must not be null for " + additive.getCode());
            assertFalse(additive.getSource().trim().isBlank(), "source must not be blank for " + additive.getCode());
        }
    }

    @Test
    @DisplayName("HIGH concern additives must have an authoritative source (EFSA, JECFA, FSSAI, IARC) and not be UNVERIFIED")
    void testHighConcernAdditivesHaveAuthoritativeSource() {
        Set<String> validAuthorities = Set.of("EFSA", "JECFA", "FSSAI", "IARC");
        List<String> violations = new ArrayList<>();

        for (AdditiveInsight additive : additives) {
            if ("HIGH".equalsIgnoreCase(additive.getConcern())) {
                String source = additive.getSource();
                if (source == null || source.isBlank()) {
                    violations.add(additive.getCode() + " (" + additive.getName() + "): missing source");
                } else if ("UNVERIFIED".equalsIgnoreCase(source.trim())) {
                    violations.add(additive.getCode() + " (" + additive.getName() + "): source cannot be UNVERIFIED for HIGH concern");
                } else {
                    // Source can be single authority or comma/slash separated list like "EFSA, JECFA"
                    String[] parts = source.split("[,/&]+");
                    boolean anyValid = false;
                    for (String part : parts) {
                        if (validAuthorities.contains(part.trim().toUpperCase())) {
                            anyValid = true;
                            break;
                        }
                    }
                    if (!anyValid) {
                        violations.add(additive.getCode() + " (" + additive.getName() + "): source '" + source + "' not among recognized authorities " + validAuthorities);
                    }
                }
            }
        }

        assertTrue(violations.isEmpty(),
                "Found HIGH concern additives without authoritative source:\n" + String.join("\n", violations));
    }

    @Test
    @DisplayName("Valid concern/risk values (LOW, MEDIUM, HIGH)")
    void testValidConcernValues() {
        Set<String> validConcerns = Set.of("LOW", "MEDIUM", "HIGH");
        for (AdditiveInsight additive : additives) {
            assertTrue(validConcerns.contains(additive.getConcern().trim().toUpperCase()),
                    String.format("Invalid concern value '%s' for additive %s", additive.getConcern(), additive.getCode()));
        }
    }

    @Test
    @DisplayName("Aliases are unique across additives and non-empty")
    void testAliasesUniqueAcrossAdditives() {
        Map<String, String> seenAliases = new HashMap<>();

        for (AdditiveInsight additive : additives) {
            if (additive.getAliases() != null) {
                for (String alias : additive.getAliases()) {
                    assertNotNull(alias, "Alias cannot be null in " + additive.getCode());
                    assertFalse(alias.trim().isBlank(), "Alias cannot be blank in " + additive.getCode());

                    String normalized = alias.trim().toLowerCase();
                    if (seenAliases.containsKey(normalized)) {
                        fail(String.format("Duplicate alias '%s' found in %s and %s",
                                alias, additive.getCode(), seenAliases.get(normalized)));
                    }
                    seenAliases.put(normalized, additive.getCode());
                }
            }
        }
        assertTrue(seenAliases.size() > 0, "Expected aliases to be populated across catalog");
    }

    @Test
    @DisplayName("allergens.json has all 14 standard allergen categories with non-empty keywords")
    void testAllergensDataIntegrity() {
        assertNotNull(allergens, "Allergens map must not be null");
        Set<String> expectedCategories = Set.of(
                "Gluten", "Crustaceans", "Eggs", "Fish",
                "Peanuts", "Soybeans", "Milk", "Tree Nuts",
                "Celery", "Mustard", "Sesame", "Sulphites",
                "Lupin", "Molluscs"
        );
        assertEquals(expectedCategories, allergens.keySet(), "Must have exactly 14 major allergen categories");

        for (Map.Entry<String, List<String>> entry : allergens.entrySet()) {
            assertFalse(entry.getValue().isEmpty(), "Category " + entry.getKey() + " must have keywords");
            for (String kw : entry.getValue()) {
                assertNotNull(kw, "Keyword cannot be null in " + entry.getKey());
                assertFalse(kw.trim().isBlank(), "Keyword cannot be blank in " + entry.getKey());
            }
        }
    }
}
