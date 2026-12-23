package com.truelabelai.truelabel_ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.config.RestClientConfig;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.exception.ExternalServiceException;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.service.impl.BarcodeLookupServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BarcodeLookupServiceTest {

    @Mock
    private RestClient restClient;

    @Mock
    @SuppressWarnings("rawtypes")
    private RestClient.RequestHeadersUriSpec requestHeadersUriSpec;

    @Mock
    @SuppressWarnings("rawtypes")
    private RestClient.RequestHeadersSpec requestHeadersSpec;

    @Mock
    private RestClient.ResponseSpec responseSpec;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private BarcodeLookupServiceImpl service;

    private static final String FIXTURE_JSON = """
            {
              "status": 1,
              "status_verbose": "product found",
              "product": {
                "product_name": "Organic Hazelnut Spread",
                "ingredients_text": "Hazelnuts (13%), cane sugar, palm oil, skimmed milk powder (8.7%), fat-reduced cocoa (7.4%), salt (0.1%)",
                "nutriments": {
                  "energy-kcal_100g": 539.0,
                  "proteins_100g": 6.3,
                  "carbohydrates_100g": 57.5,
                  "sugars_100g": 56.3,
                  "fat_100g": 30.9,
                  "saturated-fat_100g": 10.6,
                  "trans-fat_100g": 0.1,
                  "fiber_100g": 3.0,
                  "sodium_100g": 0.042
                },
                "labels_tags": [
                  "en:organic",
                  "en:gluten-free"
                ]
              }
            }
            """;

    @BeforeEach
    void setUp() {
        service = new BarcodeLookupServiceImpl(restClient, objectMapper);
    }

    @Test
    @DisplayName("Maps fixture JSON correctly: sodium g->mg, percentage parsing, claims GENERAL, basis per 100g")
    @SuppressWarnings("unchecked")
    void testLookupMapsFixtureJson() {
        when(restClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.header(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(String.class)).thenReturn(FIXTURE_JSON);

        Optional<Product> resultOpt = service.lookup("3017620422003");

        assertTrue(resultOpt.isPresent());
        Product product = resultOpt.get();

        assertEquals("Organic Hazelnut Spread", product.getProductName());
        assertEquals(InputType.BARCODE, product.getInputType());
        assertEquals("3017620422003", product.getBarcode());
        assertNull(product.getRawOcrText());

        // Ingredients verification
        assertEquals(6, product.getIngredients().size());
        Ingredient ing1 = product.getIngredients().get(0);
        assertEquals("Hazelnuts", ing1.getName());
        assertEquals(13.0, ing1.getPercentage());
        assertEquals(1, ing1.getOrderIndex());

        Ingredient ing2 = product.getIngredients().get(1);
        assertEquals("cane sugar", ing2.getName());
        assertNull(ing2.getPercentage());
        assertEquals(2, ing2.getOrderIndex());

        Ingredient ing4 = product.getIngredients().get(3);
        assertEquals("skimmed milk powder", ing4.getName());
        assertEquals(8.7, ing4.getPercentage());
        assertEquals(4, ing4.getOrderIndex());

        Ingredient ing5 = product.getIngredients().get(4);
        assertEquals("fat-reduced cocoa", ing5.getName());
        assertEquals(7.4, ing5.getPercentage());
        assertEquals(5, ing5.getOrderIndex());

        // Composition verification: sodium_100g 0.042g * 1000 = 42.0mg
        assertNotNull(product.getComposition());
        assertEquals("100g", product.getComposition().getServingSize());
        assertEquals("per 100g", product.getComposition().getAdditionalNutrients().get("basis"));
        assertEquals(539.0, product.getComposition().getEnergyKcal());
        assertEquals(6.3, product.getComposition().getProteinG());
        assertEquals(57.5, product.getComposition().getCarbohydratesG());
        assertEquals(56.3, product.getComposition().getTotalSugarG());
        assertEquals(30.9, product.getComposition().getTotalFatG());
        assertEquals(10.6, product.getComposition().getSaturatedFatG());
        assertEquals(0.1, product.getComposition().getTransFatG());
        assertEquals(3.0, product.getComposition().getFibreG());
        assertEquals(42.0, product.getComposition().getSodiumMg(), 0.001);

        // Claims verification
        assertEquals(2, product.getClaims().size());
        assertEquals("organic", product.getClaims().get(0).getText());
        assertEquals("GENERAL", product.getClaims().get(0).getCategory());
        assertEquals("gluten free", product.getClaims().get(1).getText());
        assertEquals("GENERAL", product.getClaims().get(1).getCategory());

        // MayContain empty when traces_tags not present in OFF response
        assertNotNull(product.getMayContain());
        assertTrue(product.getMayContain().isEmpty());
    }

    @Test
    @DisplayName("Open Food Facts traces_tags mapped to mayContain: stripped language prefix and hyphens replaced")
    @SuppressWarnings("unchecked")
    void testLookupMapsTracesTagsToMayContain() {
        String offJson = """
                {
                  "status": 1,
                  "product": {
                    "product_name": "Crunchy Cookies",
                    "ingredients_text": "Oat flour, brown sugar",
                    "traces_tags": [
                      "en:peanuts",
                      "en:tree-nuts",
                      "fr:lupin",
                      "es:soja-y-gluten"
                    ]
                  }
                }
                """;

        when(restClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.header(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(String.class)).thenReturn(offJson);

        Optional<Product> resultOpt = service.lookup("123456789012");
        assertTrue(resultOpt.isPresent());
        Product product = resultOpt.get();

        assertNotNull(product.getMayContain());
        assertEquals(List.of("peanuts", "tree nuts", "lupin", "soja y gluten"), product.getMayContain());
    }

    @Test
    @DisplayName("Open Food Facts status 0 returns Optional.empty()")
    @SuppressWarnings("unchecked")
    void testOffStatusZeroReturnsEmpty() {
        when(restClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.header(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(String.class)).thenReturn("{\"status\": 0, \"status_verbose\": \"product not found\"}");

        Optional<Product> resultOpt = service.lookup("3017620422003");

        assertTrue(resultOpt.isEmpty());
    }

    @Test
    @DisplayName("Network failure from Open Food Facts throws ExternalServiceException")
    @SuppressWarnings("unchecked")
    void testNetworkFailureThrowsExternalServiceException() {
        when(restClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.header(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.retrieve()).thenThrow(new ResourceAccessException("Connection timed out"));

        assertThrows(ExternalServiceException.class, () -> service.lookup("3017620422003"));
    }

    @Test
    @DisplayName("Converts energy from energy_100g (kJ) to kcal when energy-kcal_100g is missing")
    @SuppressWarnings("unchecked")
    void testLookupEnergyConversionFromKj() {
        String json = """
                {
                  "status": 1,
                  "product": {
                    "product_name": "Energy Bar",
                    "nutriments": {
                      "energy_100g": 1674.0
                    }
                  }
                }
                """;

        when(restClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.header(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(String.class)).thenReturn(json);

        Optional<Product> result = service.lookup("111111");
        assertTrue(result.isPresent());
        // 1674.0 / 4.184 = 400.09559 -> 400.1
        assertEquals(400.1, result.get().getComposition().getEnergyKcal(), 0.01);
    }

    @Test
    @DisplayName("Converts energy from energy-kj_100g to kcal when energy-kcal_100g and energy_100g are missing")
    @SuppressWarnings("unchecked")
    void testLookupEnergyConversionFromEnergyKj() {
        String json = """
                {
                  "status": 1,
                  "product": {
                    "product_name": "Energy Bar",
                    "nutriments": {
                      "energy-kj_100g": 2092.0
                    }
                  }
                }
                """;

        when(restClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.header(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(String.class)).thenReturn(json);

        Optional<Product> result = service.lookup("111111");
        assertTrue(result.isPresent());
        // 2092.0 / 4.184 = 500.0
        assertEquals(500.0, result.get().getComposition().getEnergyKcal(), 0.01);
    }

    @Test
    @DisplayName("Calculates sodium from salt_100g * 400 when sodium_100g is missing")
    @SuppressWarnings("unchecked")
    void testLookupSodiumConversionFromSalt() {
        String json = """
                {
                  "status": 1,
                  "product": {
                    "product_name": "Salted Crackers",
                    "nutriments": {
                      "salt_100g": 1.25
                    }
                  }
                }
                """;

        when(restClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.header(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(String.class)).thenReturn(json);

        Optional<Product> result = service.lookup("222222");
        assertTrue(result.isPresent());
        // 1.25 * 400 = 500.0 mg
        assertEquals(500.0, result.get().getComposition().getSodiumMg(), 0.01);
    }

    @Test
    @DisplayName("Maps added-sugars_100g to addedSugarG in Composition")
    @SuppressWarnings("unchecked")
    void testLookupAddedSugarMapping() {
        String json = """
                {
                  "status": 1,
                  "product": {
                    "product_name": "Sweet Cereal",
                    "nutriments": {
                      "sugars_100g": 25.0,
                      "added-sugars_100g": 18.5
                    }
                  }
                }
                """;

        when(restClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.header(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(String.class)).thenReturn(json);

        Optional<Product> result = service.lookup("333333");
        assertTrue(result.isPresent());
        assertEquals(25.0, result.get().getComposition().getTotalSugarG());
        assertEquals(18.5, result.get().getComposition().getAddedSugarG());
    }

    @Test
    @DisplayName("Maps allergens_tags to declaredAllergens on Product")
    @SuppressWarnings("unchecked")
    void testLookupMapsAllergensTagsToDeclaredAllergens() {
        String json = """
                {
                  "status": 1,
                  "product": {
                    "product_name": "Chocolate Hazelnut Wafer",
                    "allergens_tags": [
                      "en:milk",
                      "en:nuts",
                      "en:soybeans",
                      "en:gluten"
                    ]
                  }
                }
                """;

        when(restClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.header(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(String.class)).thenReturn(json);

        Optional<Product> result = service.lookup("444444");
        assertTrue(result.isPresent());
        assertEquals(List.of("en:milk", "en:nuts", "en:soybeans", "en:gluten"), result.get().getDeclaredAllergens());
    }

    @Test
    @DisplayName("Prefers English fields (product_name_en, ingredients_text_en) over default fields")
    @SuppressWarnings("unchecked")
    void testLookupPrefersEnglishLanguageFields() {
        String json = """
                {
                  "status": 1,
                  "product": {
                    "product_name": "Pain complet",
                    "product_name_en": "Whole Wheat Bread",
                    "ingredients_text": "Farine de ble complete, eau, sel",
                    "ingredients_text_en": "Whole wheat flour, water, salt"
                  }
                }
                """;

        when(restClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.header(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(String.class)).thenReturn(json);

        Optional<Product> result = service.lookup("555555");
        assertTrue(result.isPresent());
        assertEquals("Whole Wheat Bread", result.get().getProductName());
        assertEquals(3, result.get().getIngredients().size());
        assertEquals("Whole wheat flour", result.get().getIngredients().get(0).getName());
    }

    @Test
    @DisplayName("Stores nova_group in additionalNutrients['off_nova_group']")
    @SuppressWarnings("unchecked")
    void testLookupStoresNovaGroup() {
        String json = """
                {
                  "status": 1,
                  "product": {
                    "product_name": "Processed Snack",
                    "nova_group": 4
                  }
                }
                """;

        when(restClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.header(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(String.class)).thenReturn(json);

        Optional<Product> result = service.lookup("666666");
        assertTrue(result.isPresent());
        assertEquals("4", result.get().getComposition().getAdditionalNutrients().get("off_nova_group"));
    }

    @Test
    @DisplayName("Requests only needed fields via fields query parameter in OFF request URI")
    @SuppressWarnings("unchecked")
    void testLookupRequestsOnlyNeededFields() {
        org.mockito.ArgumentCaptor<String> uriCaptor = org.mockito.ArgumentCaptor.forClass(String.class);

        when(restClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(uriCaptor.capture(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.header(anyString(), anyString())).thenReturn(requestHeadersSpec);
        when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(String.class)).thenReturn("{\"status\": 1, \"product\": {\"product_name\": \"Test\"}}");

        service.lookup("777777");

        String uri = uriCaptor.getValue();
        assertTrue(uri.contains("fields="), "URI should specify fields parameter");
        assertTrue(uri.contains("code,product_name,product_name_en,ingredients_text,ingredients_text_en,nutriments,labels_tags,traces_tags,allergens_tags,categories_tags,nova_group,nutriscore_grade"));
    }

    @Test
    @DisplayName("parseCategory extracts the most specific entry (last entry) without language prefix and replaces hyphens with spaces")
    void testParseCategoryMostSpecificTag() throws Exception {
        String json = """
                {
                  "categories_tags": [
                    "en:plant-based-foods-and-beverages",
                    "en:cereals-and-potatoes",
                    "en:cereals-and-their-products",
                    "en:breakfast-cereals",
                    "en:rolled-oats"
                  ]
                }
                """;
        var node = objectMapper.readTree(json);
        String category = service.parseCategory(node);
        assertEquals("rolled oats", category);
    }

    @Test
    @DisplayName("parseCategory handles empty or missing categories_tags")
    void testParseCategoryEmpty() throws Exception {
        assertNull(service.parseCategory(null));
        assertNull(service.parseCategory(objectMapper.readTree("{}")));
        assertNull(service.parseCategory(objectMapper.readTree("{\"categories_tags\": []}")));
    }

    @Test
    @DisplayName("BarcodeLookupService timeout surfaces as ExternalServiceException")
    void testSlowUpstreamCausesTimeout() throws Exception {
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress(0), 0);
        server.createContext("/api/v2/product/", exchange -> {
            try {
                Thread.sleep(300);
            } catch (InterruptedException ignored) {}
            byte[] response = "{}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            try {
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
                exchange.close();
            } catch (Exception ignored) {}
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            RestClient timeoutRestClient = RestClientConfig.buildRestClient(500, 50);
            BarcodeLookupServiceImpl lookupService = new BarcodeLookupServiceImpl(timeoutRestClient, objectMapper);
            org.springframework.test.util.ReflectionTestUtils.setField(lookupService, "offUrlTemplate", "http://localhost:" + port + "/api/v2/product/{barcode}.json");

            ExternalServiceException ex = assertThrows(ExternalServiceException.class, () -> lookupService.lookup("737628064502"));
            assertTrue(ex.getMessage().toLowerCase().contains("network error") || ex.getMessage().toLowerCase().contains("timeout") || ex.getMessage().toLowerCase().contains("failed to reach"));
        } finally {
            server.stop(0);
        }
    }
}
