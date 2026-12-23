package com.truelabelai.truelabel_ai.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.dto.response.TagResult;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.service.impl.InsightsServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.fail;

public class GoldenAllergenTest {

    private InsightsServiceImpl insightsService;
    private static final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @BeforeEach
    void setUp() {
        insightsService = new InsightsServiceImpl(objectMapper);
        insightsService.init();
    }

    public static class TestCase {
        public String ingredient;
        public List<String> expectedAllergens;
        public List<String> expectedMayContain;
        public Map<String, Boolean> expectedDietTags;

        @Override
        public String toString() {
            return ingredient;
        }
    }

    static Stream<TestCase> loadTestCases() throws Exception {
        ClassPathResource resource = new ClassPathResource("golden/allergen-cases.json");
        try (InputStream is = resource.getInputStream()) {
            List<TestCase> list = objectMapper.readValue(is, new TypeReference<>() {});
            return list.stream();
        }
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("loadTestCases")
    void testGoldenDatasetCase(TestCase tc) {
        Product product = Product.builder()
                .productName("Test Product")
                .inputType(InputType.IMAGE)
                .ingredients(List.of(
                        Ingredient.builder().name(tc.ingredient).orderIndex(1).build()
                ))
                .build();

        ProductInsights insights = insightsService.analyze(product);

        List<String> actualAllergens = insights.getAllergens() != null ? new ArrayList<>(insights.getAllergens()) : new ArrayList<>();
        Collections.sort(actualAllergens);
        List<String> expectedAllergens = tc.expectedAllergens != null ? new ArrayList<>(tc.expectedAllergens) : new ArrayList<>();
        Collections.sort(expectedAllergens);

        List<String> actualMayContain = insights.getMayContainAllergens() != null ? new ArrayList<>(insights.getMayContainAllergens()) : new ArrayList<>();
        Collections.sort(actualMayContain);
        List<String> expectedMayContain = tc.expectedMayContain != null ? new ArrayList<>(tc.expectedMayContain) : new ArrayList<>();
        Collections.sort(expectedMayContain);

        StringBuilder diff = new StringBuilder();

        if (!actualAllergens.equals(expectedAllergens)) {
            diff.append(String.format("  Allergens mismatch: expected=%s, actual=%s%n", expectedAllergens, actualAllergens));
        }

        if (!actualMayContain.equals(expectedMayContain)) {
            diff.append(String.format("  MayContain mismatch: expected=%s, actual=%s%n", expectedMayContain, actualMayContain));
        }

        if (tc.expectedDietTags != null) {
            for (Map.Entry<String, Boolean> entry : tc.expectedDietTags.entrySet()) {
                String tagName = entry.getKey();
                Boolean expectedVal = entry.getValue();
                TagResult actualTag = insights.getDietTags() != null ? insights.getDietTags().get(tagName) : null;
                Boolean actualVal = actualTag != null ? actualTag.getValue() : null;
                if (!Objects.equals(expectedVal, actualVal)) {
                    diff.append(String.format("  DietTag [%s] mismatch: expected=%s, actual=%s (reason: %s)%n",
                            tagName, expectedVal, actualVal, actualTag != null ? actualTag.getReason() : "none"));
                }
            }
        }

        if (diff.length() > 0) {
            fail(String.format("Golden dataset failure for ingredient: \"%s\"%n%s", tc.ingredient, diff));
        }
    }
}
