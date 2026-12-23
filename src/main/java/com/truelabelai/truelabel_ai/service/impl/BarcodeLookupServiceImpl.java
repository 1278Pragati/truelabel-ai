package com.truelabelai.truelabel_ai.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.exception.ExternalServiceException;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.service.BarcodeLookupService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class BarcodeLookupServiceImpl implements BarcodeLookupService {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    @Value("${openfoodfacts.contact:support@truelabel.ai}")
    private String contactEmail;

    @Value("${openfoodfacts.url-template:https://world.openfoodfacts.org/api/v2/product/{barcode}.json}")
    private String offUrlTemplate = "https://world.openfoodfacts.org/api/v2/product/{barcode}.json";

    public static final String OFF_FIELDS = "code,product_name,product_name_en,ingredients_text,ingredients_text_en,nutriments,labels_tags,traces_tags,allergens_tags,categories_tags,nova_group,nutriscore_grade";

    public BarcodeLookupServiceImpl(@Qualifier("offRestClient") RestClient restClient, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    private static final Pattern PERCENT_PATTERN = Pattern.compile("\\s*\\(\\s*(\\d+(?:\\.\\d+)?)\\s*%\\s*\\)");

    @Override
    public Optional<Product> lookup(String barcode) {
        String userAgent = "TrueLabelAI/0.1 (" + contactEmail + ")";
        String responseBody;
        try {
            String uriString = offUrlTemplate;
            if (!uriString.contains("fields=")) {
                uriString += (uriString.contains("?") ? "&" : "?") + "fields=" + OFF_FIELDS;
            }

            responseBody = restClient.get()
                    .uri(uriString, barcode)
                    .header("User-Agent", userAgent)
                    .retrieve()
                    .body(String.class);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 404) {
                return Optional.empty();
            }
            log.error("Open Food Facts API error [HTTP {}]: {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new ExternalServiceException("Open Food Facts service returned error " + e.getStatusCode(), e);
        } catch (ResourceAccessException e) {
            log.error("Network I/O error contacting Open Food Facts for barcode {}: {}", barcode, e.getMessage());
            throw new ExternalServiceException("Network error contacting Open Food Facts: " + e.getMessage(), e);
        } catch (ExternalServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("Unexpected error contacting Open Food Facts for barcode {}: {}", barcode, e.getMessage());
            throw new ExternalServiceException("Failed to reach Open Food Facts: " + e.getMessage(), e);
        }

        if (responseBody == null || responseBody.isBlank()) {
            return Optional.empty();
        }

        try {
            JsonNode rootNode = objectMapper.readTree(responseBody);
            JsonNode statusNode = rootNode.get("status");
            if (statusNode == null || statusNode.asInt() != 1) {
                return Optional.empty();
            }

            JsonNode productNode = rootNode.get("product");
            if (productNode == null || !productNode.isObject()) {
                return Optional.empty();
            }

            return Optional.of(mapToProduct(barcode, productNode));
        } catch (Exception e) {
            log.error("Failed to parse Open Food Facts JSON response: {}", e.getMessage(), e);
            throw new ExternalServiceException("Failed to parse Open Food Facts response", e);
        }
    }

    @Override
    public Product mapToProduct(String barcode, JsonNode productNode) {
        String productName = "Unknown Product";
        if (productNode != null && productNode.hasNonNull("product_name_en")) {
            String nameEn = productNode.get("product_name_en").asText().trim();
            if (!nameEn.isEmpty()) {
                productName = nameEn;
            }
        }
        if ("Unknown Product".equals(productName) && productNode != null && productNode.hasNonNull("product_name")) {
            String name = productNode.get("product_name").asText().trim();
            if (!name.isEmpty()) {
                productName = name;
            }
        }

        String ingredientsText = null;
        if (productNode != null && productNode.hasNonNull("ingredients_text_en")) {
            String textEn = productNode.get("ingredients_text_en").asText().trim();
            if (!textEn.isEmpty()) {
                ingredientsText = textEn;
            }
        }
        if (ingredientsText == null && productNode != null && productNode.hasNonNull("ingredients_text")) {
            String text = productNode.get("ingredients_text").asText().trim();
            if (!text.isEmpty()) {
                ingredientsText = text;
            }
        }

        List<Ingredient> ingredients = parseIngredients(ingredientsText);
        Composition composition = parseComposition(productNode);
        List<Claim> claims = parseClaims(productNode);
        List<String> mayContain = parseMayContain(productNode);
        List<String> declaredAllergens = parseDeclaredAllergens(productNode);
        String category = parseCategory(productNode);

        return Product.builder()
                .productName(productName)
                .inputType(InputType.BARCODE)
                .barcode(barcode)
                .rawOcrText(null)
                .ingredients(ingredients)
                .claims(claims)
                .composition(composition)
                .mayContain(mayContain)
                .declaredAllergens(declaredAllergens)
                .category(category)
                .categoryNormalized(com.truelabelai.truelabel_ai.util.CategoryNormalizer.normalize(category))
                .build();
    }

    public List<Ingredient> parseIngredients(String ingredientsText) {
        if (ingredientsText == null || ingredientsText.isBlank()) {
            return new ArrayList<>();
        }

        List<String> rawParts = new ArrayList<>();
        int parenthesisDepth = 0;
        StringBuilder current = new StringBuilder();

        for (int i = 0; i < ingredientsText.length(); i++) {
            char c = ingredientsText.charAt(i);
            if (c == '(') {
                parenthesisDepth++;
            } else if (c == ')') {
                parenthesisDepth = Math.max(0, parenthesisDepth - 1);
            }

            if (c == ',' && parenthesisDepth == 0) {
                String trimmed = current.toString().trim();
                if (!trimmed.isEmpty()) {
                    rawParts.add(trimmed);
                }
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        String lastTrimmed = current.toString().trim();
        if (!lastTrimmed.isEmpty()) {
            rawParts.add(lastTrimmed);
        }

        List<Ingredient> ingredients = new ArrayList<>();
        int orderIndex = 1;

        for (String part : rawParts) {
            Matcher matcher = PERCENT_PATTERN.matcher(part);
            Double percentage = null;
            String name = part;
            if (matcher.find()) {
                try {
                    percentage = Double.parseDouble(matcher.group(1));
                    name = matcher.replaceAll("").trim();
                } catch (NumberFormatException ignored) {
                }
            } else {
                name = part.trim();
            }

            if (name.isEmpty()) {
                name = part.trim();
            }

            ingredients.add(Ingredient.builder()
                    .name(name)
                    .percentage(percentage)
                    .orderIndex(orderIndex++)
                    .build());
        }

        return ingredients;
    }

    public Composition parseComposition(JsonNode productNode) {
        Composition composition = new Composition();
        composition.setServingSize("100g");
        composition.getAdditionalNutrients().put("basis", "per 100g");

        if (productNode != null) {
            // Store OFF nova_group in additionalNutrients as reference data
            if (productNode.hasNonNull("nova_group")) {
                String nova = productNode.get("nova_group").asText().trim();
                if (!nova.isEmpty()) {
                    composition.getAdditionalNutrients().put("off_nova_group", nova);
                }
            } else if (productNode.hasNonNull("nutriments") && productNode.get("nutriments").hasNonNull("nova-group")) {
                String nova = productNode.get("nutriments").get("nova-group").asText().trim();
                if (!nova.isEmpty()) {
                    composition.getAdditionalNutrients().put("off_nova_group", nova);
                }
            }
        }

        if (productNode == null || !productNode.hasNonNull("nutriments")) {
            return composition;
        }

        JsonNode nutriments = productNode.get("nutriments");
        if (!nutriments.isObject()) {
            return composition;
        }

        // Energy: if energy-kcal_100g missing, convert from energy_100g or energy-kj_100g (kJ / 4.184 -> kcal rounded to 1 decimal)
        Double energyKcal = getDouble(nutriments, "energy-kcal_100g");
        if (energyKcal == null) {
            Double energyKj = getDouble(nutriments, "energy_100g");
            if (energyKj == null) {
                energyKj = getDouble(nutriments, "energy-kj_100g");
            }
            if (energyKj != null) {
                energyKcal = Math.round((energyKj / 4.184) * 10.0) / 10.0;
            }
        }
        composition.setEnergyKcal(energyKcal);

        composition.setProteinG(getDouble(nutriments, "proteins_100g"));
        composition.setCarbohydratesG(getDouble(nutriments, "carbohydrates_100g"));
        composition.setTotalSugarG(getDouble(nutriments, "sugars_100g"));
        composition.setAddedSugarG(getDouble(nutriments, "added-sugars_100g"));
        composition.setTotalFatG(getDouble(nutriments, "fat_100g"));
        composition.setSaturatedFatG(getDouble(nutriments, "saturated-fat_100g"));
        composition.setTransFatG(getDouble(nutriments, "trans-fat_100g"));
        composition.setFibreG(getDouble(nutriments, "fiber_100g"));

        // Sodium: if sodium_100g missing, calculate from salt_100g * 400
        Double sodiumG = getDouble(nutriments, "sodium_100g");
        if (sodiumG != null) {
            composition.setSodiumMg(sodiumG * 1000.0);
        } else {
            Double saltG = getDouble(nutriments, "salt_100g");
            if (saltG != null) {
                composition.setSodiumMg(saltG * 400.0);
            }
        }

        return composition;
    }

    public List<Claim> parseClaims(JsonNode productNode) {
        List<Claim> claims = new ArrayList<>();
        if (productNode == null || !productNode.hasNonNull("labels_tags")) {
            return claims;
        }

        JsonNode tagsNode = productNode.get("labels_tags");
        if (!tagsNode.isArray()) {
            return claims;
        }

        for (JsonNode tagNode : tagsNode) {
            String tag = tagNode.asText().trim();
            if (!tag.isEmpty()) {
                String readable = tag;
                if (readable.contains(":")) {
                    readable = readable.substring(readable.indexOf(':') + 1);
                }
                readable = readable.replace('-', ' ').replace('_', ' ').trim();
                if (!readable.isEmpty()) {
                    claims.add(Claim.builder()
                            .text(readable)
                            .category("GENERAL")
                            .build());
                }
            }
        }
        return claims;
    }

    public List<String> parseMayContain(JsonNode productNode) {
        List<String> mayContain = new ArrayList<>();
        if (productNode == null || !productNode.hasNonNull("traces_tags")) {
            return mayContain;
        }

        JsonNode tagsNode = productNode.get("traces_tags");
        if (!tagsNode.isArray()) {
            return mayContain;
        }

        for (JsonNode tagNode : tagsNode) {
            String tag = tagNode.asText().trim();
            if (!tag.isEmpty()) {
                String readable = tag;
                if (readable.contains(":")) {
                    readable = readable.substring(readable.indexOf(':') + 1);
                }
                readable = readable.replace('-', ' ').trim();
                if (!readable.isEmpty()) {
                    mayContain.add(readable);
                }
            }
        }
        return mayContain;
    }

    public List<String> parseDeclaredAllergens(JsonNode productNode) {
        List<String> declaredAllergens = new ArrayList<>();
        if (productNode == null || !productNode.hasNonNull("allergens_tags")) {
            return declaredAllergens;
        }

        JsonNode tagsNode = productNode.get("allergens_tags");
        if (!tagsNode.isArray()) {
            return declaredAllergens;
        }

        for (JsonNode tagNode : tagsNode) {
            String tag = tagNode.asText().trim();
            if (!tag.isEmpty()) {
                declaredAllergens.add(tag);
            }
        }
        return declaredAllergens;
    }

    public String parseCategory(JsonNode productNode) {
        if (productNode == null || !productNode.hasNonNull("categories_tags")) {
            return null;
        }

        JsonNode tagsNode = productNode.get("categories_tags");
        if (!tagsNode.isArray() || tagsNode.isEmpty()) {
            return null;
        }

        String lastTag = null;
        for (JsonNode tagNode : tagsNode) {
            String tag = tagNode.asText().trim();
            if (!tag.isEmpty()) {
                lastTag = tag;
            }
        }

        if (lastTag == null) {
            return null;
        }

        String readable = lastTag;
        if (readable.contains(":")) {
            readable = readable.substring(readable.indexOf(':') + 1);
        }
        readable = readable.replace('-', ' ').replace('_', ' ').trim();
        return readable.isEmpty() ? null : readable;
    }

    private Double getDouble(JsonNode node, String fieldName) {
        if (node == null || !node.hasNonNull(fieldName)) {
            return null;
        }
        JsonNode field = node.get(fieldName);
        if (field.isNumber()) {
            return field.asDouble();
        }
        if (field.isTextual()) {
            try {
                return Double.parseDouble(field.asText());
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }
}
