package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.extraction.ProductExtractionDto;
import com.truelabelai.truelabel_ai.dto.request.ProductUpdateRequest;
import com.truelabelai.truelabel_ai.dto.response.ProductResponse;
import com.truelabelai.truelabel_ai.dto.response.UploadResult;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.exception.ConflictException;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.repository.AiReportRepository;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.service.impl.ProductServiceImpl;
import com.truelabelai.truelabel_ai.util.ContentHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private OcrService ocrService;

    @Mock
    private ExtractionParserService parserService;

    @Mock
    private ExtractionValidationService validationService;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private AiReportRepository aiReportRepository;

    @Mock
    private ScanHistoryService scanHistoryService;

    @Mock
    private BarcodeLookupService barcodeLookupService;

    @Mock
    private InsightsService insightsService;

    @Mock
    private WebPageFetchService webPageFetchService;

    @Mock
    private HtmlExtractionService htmlExtractionService;

    @Mock
    private com.truelabelai.truelabel_ai.client.GeminiApiClient geminiApiClient;

    @Mock
    private com.truelabelai.truelabel_ai.validator.UrlSafetyValidator urlSafetyValidator;

    private ProductService productService;
    private final ProductValidator productValidator = new ProductValidator();

    @BeforeEach
    void setUp() {
        productService = new ProductServiceImpl(
                ocrService,
                parserService,
                validationService,
                productValidator,
                barcodeLookupService,
                insightsService,
                productRepository,
                aiReportRepository,
                scanHistoryService,
                webPageFetchService,
                htmlExtractionService,
                geminiApiClient,
                urlSafetyValidator
        );
    }

    @Test
    @DisplayName("Duplicate upload returns created=false and does not call save")
    void testDuplicateUploadReturnsCreatedFalse() {
        MockMultipartFile image = new MockMultipartFile("image", "label.jpg", "image/jpeg", "dummy".getBytes());
        String rawOcr = "{\"productName\":\"Oat Bar\"}";
        List<Ingredient> ingredients = List.of(Ingredient.builder().name("Oats").orderIndex(1).build());
        Composition composition = Composition.builder().energyKcal(120.0).sodiumMg(10.0).build();
        ProductExtractionDto mockDto = new ProductExtractionDto("Oat Bar", Collections.emptyList(), Collections.emptyList(), null);

        when(ocrService.extractText(image)).thenReturn(rawOcr);
        when(parserService.parseExtraction(rawOcr)).thenReturn(mockDto);
        when(parserService.extractProductName(mockDto)).thenReturn("Oat Bar");
        when(parserService.extractIngredients(mockDto)).thenReturn(ingredients);
        when(parserService.extractClaims(mockDto)).thenReturn(Collections.emptyList());
        when(parserService.extractComposition(mockDto)).thenReturn(composition);

        String expectedHash = ContentHasher.hash("Oat Bar", ingredients, composition);
        Product existingProduct = Product.builder()
                .id(42L)
                .productName("Oat Bar")
                .inputType(InputType.IMAGE)
                .contentHash(expectedHash)
                .ingredients(ingredients)
                .composition(composition)
                .createdAt(LocalDateTime.now())
                .build();

        when(productRepository.findByContentHash(expectedHash)).thenReturn(Optional.of(existingProduct));

        UploadResult result = productService.processProductImage(image);

        assertNotNull(result);
        assertFalse(result.created());
        assertEquals(42L, result.product().getId());

        verify(productRepository, never()).saveAndFlush(any());
        verify(productRepository, never()).save(any());
    }

    @Test
    @DisplayName("New upload returns created=true and saves entity")
    void testNewUploadReturnsCreatedTrue() {
        MockMultipartFile image = new MockMultipartFile("image", "new.jpg", "image/jpeg", "dummy".getBytes());
        String rawOcr = "{\"productName\":\"Almond Milk\"}";
        List<Ingredient> ingredients = List.of(Ingredient.builder().name("Almonds").orderIndex(1).build());
        Composition composition = Composition.builder().energyKcal(40.0).sodiumMg(50.0).build();
        ProductExtractionDto mockDto = new ProductExtractionDto("Almond Milk", Collections.emptyList(), Collections.emptyList(), null);

        when(ocrService.extractText(image)).thenReturn(rawOcr);
        when(parserService.parseExtraction(rawOcr)).thenReturn(mockDto);
        when(parserService.extractProductName(mockDto)).thenReturn("Almond Milk");
        when(parserService.extractIngredients(mockDto)).thenReturn(ingredients);
        when(parserService.extractClaims(mockDto)).thenReturn(Collections.emptyList());
        when(parserService.extractComposition(mockDto)).thenReturn(composition);

        String expectedHash = ContentHasher.hash("Almond Milk", ingredients, composition);
        when(productRepository.findByContentHash(expectedHash)).thenReturn(Optional.empty());

        Product savedProduct = Product.builder()
                .id(99L)
                .productName("Almond Milk")
                .inputType(InputType.IMAGE)
                .contentHash(expectedHash)
                .ingredients(ingredients)
                .composition(composition)
                .createdAt(LocalDateTime.now())
                .build();

        when(productRepository.saveAndFlush(any(Product.class))).thenReturn(savedProduct);

        UploadResult result = productService.processProductImage(image);

        assertTrue(result.created());
        assertEquals(99L, result.product().getId());
        verify(productRepository, times(1)).saveAndFlush(any(Product.class));
    }

    @Test
    @DisplayName("Delete missing product ID throws ResourceNotFoundException")
    void testDeleteMissingProductThrowsNotFound() {
        when(productRepository.existsById(404L)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> productService.deleteProduct(404L));

        verify(aiReportRepository, never()).deleteByProductId(anyLong());
        verify(productRepository, never()).deleteById(anyLong());
    }

    @Test
    @DisplayName("Delete existing product deletes AiReport and UserScans first then Product")
    void testDeleteExistingProductDeletesReportAndProduct() {
        when(productRepository.existsById(1L)).thenReturn(true);

        productService.deleteProduct(1L);

        verify(scanHistoryService).deleteByProductId(1L);
        verify(aiReportRepository).deleteByProductId(1L);
        verify(productRepository).deleteById(1L);
    }

    @Test
    @DisplayName("updateProduct: null fields leave existing data unchanged")
    void testUpdateNullFieldsUnchanged() {
        List<Ingredient> existingIngredients = new ArrayList<>(
                List.of(Ingredient.builder().name("Oats").percentage(80.0).orderIndex(1).build())
        );
        Composition existingComp = Composition.builder().energyKcal(150.0).proteinG(5.0).sodiumMg(10.0).build();

        Product product = Product.builder()
                .id(1L)
                .productName("Oat Crunch")
                .inputType(InputType.IMAGE)
                .ingredients(existingIngredients)
                .claims(new ArrayList<>())
                .composition(existingComp)
                .createdAt(LocalDateTime.now())
                .build();

        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(productRepository.findByContentHash(any())).thenReturn(Optional.empty());
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        // Only update proteinG, leave name and ingredients null
        ProductUpdateRequest request = ProductUpdateRequest.builder()
                .composition(Composition.builder().energyKcal(150.0).proteinG(8.0).sodiumMg(10.0).build())
                .build();

        ProductResponse response = productService.updateProduct(1L, request);

        assertEquals("Oat Crunch", response.getProductName(), "Name must be unchanged");
        assertEquals(1, response.getIngredients().size(), "Ingredients must be unchanged");
        assertEquals("Oats", response.getIngredients().get(0).getName());
        assertEquals(8.0, response.getComposition().getProteinG());
    }

    @Test
    @DisplayName("updateProduct: hash collision with different product throws ConflictException")
    void testUpdateHashCollisionThrowsConflict() {
        List<Ingredient> newIngredients = List.of(
                Ingredient.builder().name("Chia").percentage(50.0).orderIndex(1).build()
        );
        Composition newComp = Composition.builder().energyKcal(100.0).sodiumMg(20.0).build();

        Product product = Product.builder()
                .id(1L)
                .productName("Original Name")
                .inputType(InputType.IMAGE)
                .ingredients(new ArrayList<>())
                .claims(new ArrayList<>())
                .composition(Composition.builder().build())
                .createdAt(LocalDateTime.now())
                .build();

        Product conflicting = Product.builder()
                .id(99L)
                .productName("Chia Bar")
                .contentHash("some-hash")
                .build();

        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(productRepository.findByContentHash(any())).thenReturn(Optional.of(conflicting));

        ProductUpdateRequest request = ProductUpdateRequest.builder()
                .productName("Chia Bar")
                .ingredients(newIngredients)
                .composition(newComp)
                .build();

        assertThrows(ConflictException.class, () -> productService.updateProduct(1L, request));
    }

    @Test
    @DisplayName("updateProduct: deletes stale AI report after edit")
    void testUpdateDeletesStaleAiReport() {
        Product product = Product.builder()
                .id(5L)
                .productName("Old Name")
                .inputType(InputType.IMAGE)
                .ingredients(new ArrayList<>())
                .claims(new ArrayList<>())
                .composition(Composition.builder().build())
                .createdAt(LocalDateTime.now())
                .build();

        when(productRepository.findById(5L)).thenReturn(Optional.of(product));
        when(productRepository.findByContentHash(any())).thenReturn(Optional.empty());
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductUpdateRequest request = ProductUpdateRequest.builder()
                .productName("New Name")
                .build();

        productService.updateProduct(5L, request);

        verify(aiReportRepository, times(1)).deleteByProductId(5L);
    }

    @Test
    @DisplayName("Cached barcode returns created=false and does not call lookup")
    void testProcessBarcodeCachedReturnsCreatedFalse() {
        String barcode = "3017620422003";
        Product existing = Product.builder()
                .id(42L)
                .productName("Nutella")
                .inputType(InputType.BARCODE)
                .barcode(barcode)
                .createdAt(LocalDateTime.now())
                .build();

        when(productRepository.findByBarcode(barcode)).thenReturn(Optional.of(existing));

        UploadResult result = productService.processBarcode(barcode);

        assertFalse(result.created());
        assertEquals("Nutella", result.product().getProductName());
        assertEquals(42L, result.product().getId());
        verify(barcodeLookupService, never()).lookup(any());
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Barcode not found in Open Food Facts throws ResourceNotFoundException")
    void testProcessBarcodeNotFoundInOffThrowsResourceNotFoundException() {
        String barcode = "3017620422003";
        when(productRepository.findByBarcode(barcode)).thenReturn(Optional.empty());
        when(barcodeLookupService.lookup(barcode)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                () -> productService.processBarcode(barcode));
        assertEquals("Barcode not found in Open Food Facts", ex.getMessage());
    }

    @Test
    @DisplayName("New barcode found in Open Food Facts saves and returns created=true")
    void testProcessBarcodeNewBarcodeSavesSuccessfully() {
        String barcode = "3017620422003";
        Product fetched = Product.builder()
                .productName("Nutella")
                .inputType(InputType.BARCODE)
                .barcode(barcode)
                .ingredients(List.of(Ingredient.builder().name("Hazelnuts").percentage(13.0).orderIndex(1).build()))
                .composition(Composition.builder().energyKcal(539.0).sodiumMg(42.0).build())
                .build();

        Product saved = Product.builder()
                .id(99L)
                .productName("Nutella")
                .inputType(InputType.BARCODE)
                .barcode(barcode)
                .createdAt(LocalDateTime.now())
                .build();

        when(productRepository.findByBarcode(barcode)).thenReturn(Optional.empty());
        when(barcodeLookupService.lookup(barcode)).thenReturn(Optional.of(fetched));
        when(productRepository.findByContentHash(any())).thenReturn(Optional.empty());
        when(productRepository.saveAndFlush(any(Product.class))).thenReturn(saved);

        UploadResult result = productService.processBarcode(barcode);

        assertTrue(result.created());
        assertEquals(99L, result.product().getId());
        verify(productRepository).saveAndFlush(any(Product.class));
    }

    @Test
    @DisplayName("processProductUrl returns created=false if normalized URL already exists in repository")
    void testProcessProductUrlDeduplicatesByUrl() {
        String rawUrl = "https://example.com/product/oats?utm_source=test#desc";
        String normalizedUrl = "https://example.com/product/oats";

        Product existing = Product.builder()
                .id(50L)
                .productName("Organic Oats")
                .inputType(InputType.URL)
                .sourceUrl(normalizedUrl)
                .createdAt(LocalDateTime.now())
                .build();

        when(productRepository.findBySourceUrl(normalizedUrl)).thenReturn(Optional.of(existing));

        UploadResult result = productService.processProductUrl(rawUrl);

        assertFalse(result.created());
        assertEquals(50L, result.product().getId());
        assertEquals("Organic Oats", result.product().getProductName());
        verify(webPageFetchService, never()).fetchHtml(any());
        verify(geminiApiClient, never()).generateContent(any());
    }

    @Test
    @DisplayName("processProductUrl with null or blank URL throws UrlNotAllowedException")
    void testProcessProductUrlBlankThrows() {
        assertThrows(com.truelabelai.truelabel_ai.exception.UrlNotAllowedException.class,
                () -> productService.processProductUrl("   "));
    }

    @Test
    @DisplayName("ProductService external methods are not annotated with @Transactional to keep network calls outside DB transactions")
    void testMethodsNotTransactional() throws Exception {
        assertFalse(ProductServiceImpl.class.getMethod("processProductImage", MultipartFile.class).isAnnotationPresent(Transactional.class),
                "processProductImage must not be @Transactional");
        assertFalse(ProductServiceImpl.class.getMethod("processBarcode", String.class).isAnnotationPresent(Transactional.class),
                "processBarcode must not be @Transactional");
        assertFalse(ProductServiceImpl.class.getMethod("processBarcodeLabelImage", String.class, MultipartFile.class).isAnnotationPresent(Transactional.class),
                "processBarcodeLabelImage must not be @Transactional");
        assertFalse(ProductServiceImpl.class.getMethod("processProductUrl", String.class).isAnnotationPresent(Transactional.class),
                "processProductUrl must not be @Transactional");
    }

    @Test
    @DisplayName("processBarcodeLabelImage uses existing barcode product name when OCR extracts 'Unknown Product'")
    void testBarcodeLabelImageUsesExistingNameWhenExtractionReturnsUnknownProduct() {
        String barcode = "8901234567890";
        MockMultipartFile image = new MockMultipartFile("image", "label.jpg", "image/jpeg", "dummy".getBytes());
        String rawOcr = "{\"productName\":\"Unknown Product\"}";
        List<Ingredient> ingredients = List.of(Ingredient.builder().name("Milk Solids").orderIndex(1).build());
        Composition composition = Composition.builder().energyKcal(500.0).build();
        ProductExtractionDto mockDto = new ProductExtractionDto("Unknown Product", Collections.emptyList(), Collections.emptyList(), null);

        Product existingIncomplete = Product.builder()
                .id(101L)
                .barcode(barcode)
                .productName("Cadbury Dairy Milk")
                .inputType(InputType.BARCODE)
                .ingredients(Collections.emptyList()) // incomplete
                .build();

        when(productRepository.findByBarcode(barcode)).thenReturn(Optional.of(existingIncomplete));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        when(ocrService.extractText(image)).thenReturn(rawOcr);
        when(parserService.parseExtraction(rawOcr)).thenReturn(mockDto);
        when(parserService.extractProductName(mockDto)).thenReturn("Unknown Product");
        when(parserService.extractIngredients(mockDto)).thenReturn(ingredients);
        when(parserService.extractClaims(mockDto)).thenReturn(Collections.emptyList());
        when(parserService.extractComposition(mockDto)).thenReturn(composition);

        UploadResult result = productService.processBarcodeLabelImage(barcode, image);

        assertNotNull(result);
        assertEquals("Cadbury Dairy Milk", result.product().getProductName(),
                "Product name should come from existing barcode product");
        verify(validationService).validateDomainData(eq("Cadbury Dairy Milk"), eq(ingredients), any(), eq(composition));
    }

    @Test
    @DisplayName("mergePartialProduct converts per-serving extracted nutrients to per-100g when existing basis is per-100g")
    void testMergePartialProductConvertsPerServingToPer100g() {
        ProductRepository prodRepo = mock(ProductRepository.class);
        AiReportRepository aiRepo = mock(AiReportRepository.class);
        com.truelabelai.truelabel_ai.service.impl.ProductPersistenceServiceImpl persistenceService =
                new com.truelabelai.truelabel_ai.service.impl.ProductPersistenceServiceImpl(prodRepo, aiRepo);

        String barcode = "8901234567890";
        Product existingOffProduct = Product.builder()
                .id(200L)
                .barcode(barcode)
                .productName("OFF Biscuit")
                .composition(Composition.builder()
                        .servingSize("100g")
                        .energyKcal(400.0)
                        .proteinG(8.0)
                        .additionalNutrients(new java.util.HashMap<>(java.util.Map.of("basis", "per 100g")))
                        .build())
                .build();

        when(prodRepo.findByBarcode(barcode)).thenReturn(Optional.of(existingOffProduct));
        when(prodRepo.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        // Extracted from label photo: per 30g serving
        Composition extractedLabelComp = Composition.builder()
                .servingSize("30g")
                .fibreG(3.0)       // 3.0 * (100 / 30) = 10.0g per 100g
                .addedSugarG(1.5)  // 1.5 * (100 / 30) = 5.0g per 100g
                .proteinG(2.4)     // should not overwrite existing 8.0
                .build();

        ProductPersistenceService.PersistedProduct persisted = persistenceService.persistBarcodeLabelImage(
                barcode, "OFF Biscuit", "raw",
                List.of(Ingredient.builder().name("Flour").orderIndex(1).build()),
                Collections.emptyList(),
                extractedLabelComp,
                Collections.emptyList(),
                "biscuits",
                "dummyhash"
        );

        Composition merged = persisted.product().getComposition();
        assertEquals(400.0, merged.getEnergyKcal(), "Existing per-100g energyKcal preserved");
        assertEquals(8.0, merged.getProteinG(), "Existing per-100g proteinG preserved");
        assertEquals(10.0, merged.getFibreG(), "Per-serving 3g/30g converted to 10g/100g");
        assertEquals(5.0, merged.getAddedSugarG(), "Per-serving 1.5g/30g converted to 5g/100g");
    }

    @Test
    @DisplayName("mergePartialProduct skips merge and records note when per-serving conversion is impossible")
    void testMergePartialProductSkipsConversionWhenServingSizeMissing() {
        ProductRepository prodRepo = mock(ProductRepository.class);
        AiReportRepository aiRepo = mock(AiReportRepository.class);
        com.truelabelai.truelabel_ai.service.impl.ProductPersistenceServiceImpl persistenceService =
                new com.truelabelai.truelabel_ai.service.impl.ProductPersistenceServiceImpl(prodRepo, aiRepo);

        String barcode = "8901234567890";
        Product existingOffProduct = Product.builder()
                .id(201L)
                .barcode(barcode)
                .productName("OFF Biscuit")
                .composition(Composition.builder()
                        .servingSize("100g")
                        .energyKcal(400.0)
                        .additionalNutrients(new java.util.HashMap<>(java.util.Map.of("basis", "per 100g")))
                        .build())
                .build();

        when(prodRepo.findByBarcode(barcode)).thenReturn(Optional.of(existingOffProduct));
        when(prodRepo.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        // Extracted without parseable grams
        Composition extractedLabelComp = Composition.builder()
                .servingSize("1 piece")
                .fibreG(3.0)
                .build();

        ProductPersistenceService.PersistedProduct persisted = persistenceService.persistBarcodeLabelImage(
                barcode, "OFF Biscuit", "raw",
                Collections.emptyList(),
                Collections.emptyList(),
                extractedLabelComp,
                Collections.emptyList(),
                null,
                "dummyhash"
        );

        Composition merged = persisted.product().getComposition();
        assertNull(merged.getFibreG(), "Fibre should not be merged when serving size is unparseable");
        assertTrue(merged.getAdditionalNutrients().containsKey("merge_note"), "Note should be added for skipped merge");
    }

    @Test
    @DisplayName("supplementProduct upgrades generic name, fills ingredients, deduplicates claims, and deletes stale AI report")
    void testSupplementProductMergesFieldsAndInvalidatesReport() {
        ProductRepository prodRepo = mock(ProductRepository.class);
        AiReportRepository aiRepo = mock(AiReportRepository.class);
        com.truelabelai.truelabel_ai.service.impl.ProductPersistenceServiceImpl persistenceService =
                new com.truelabelai.truelabel_ai.service.impl.ProductPersistenceServiceImpl(prodRepo, aiRepo);

        Product existing = Product.builder()
                .id(300L)
                .productName("Cookie")
                .inputType(InputType.IMAGE)
                .claims(new ArrayList<>(List.of(com.truelabelai.truelabel_ai.model.Claim.builder().text("7.8g Protein").category("PROTEIN").build())))
                .composition(Composition.builder().energyKcal(552.6).proteinG(21.4).build())
                .build();

        when(prodRepo.findById(300L)).thenReturn(Optional.of(existing));
        when(prodRepo.findByContentHash(anyString())).thenReturn(Optional.empty());
        when(prodRepo.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        Product updated = persistenceService.supplementProduct(
                300L,
                "Almond Flour & Cacao Cookies",
                "back-label-ocr",
                List.of(Ingredient.builder().name("Almond Flour").orderIndex(1).build()),
                List.of(
                        com.truelabelai.truelabel_ai.model.Claim.builder().text("7.8g Protein").category("PROTEIN").build(),
                        com.truelabelai.truelabel_ai.model.Claim.builder().text("No Refined Sugar").category("SUGAR").build()
                ),
                Composition.builder().fibreG(8.5).sodiumMg(180.0).build(),
                List.of("Peanuts"),
                "cookies"
        );

        assertEquals("Almond Flour & Cacao Cookies", updated.getProductName());
        assertEquals(1, updated.getIngredients().size());
        assertEquals(2, updated.getClaims().size());
        assertEquals(8.5, updated.getComposition().getFibreG());
        assertEquals(552.6, updated.getComposition().getEnergyKcal());
        assertEquals(List.of("Peanuts"), updated.getMayContain());
        verify(aiRepo).deleteByProductId(300L);
    }

    @Test
    @DisplayName("processProductUrl enriches incomplete HTML extraction with candidate gallery images via Vision")
    void testProcessProductUrlEnrichesFromGalleryImages() {
        String url = "https://shop.example.com/products/almond-cookies";
        String html = "<html><head><title>Almond Flour & Cacao Cookies</title></head><body>7.8g Protein Per Cookie</body></html>";
        String textJson = "{\"productName\":\"Almond Flour & Cacao Cookies\",\"ingredients\":[],\"claims\":[{\"text\":\"7.8g Protein Per Cookie\",\"category\":\"PROTEIN\"}],\"composition\":null}";
        String visionJson = "{\"productName\":\"Almond Flour & Cacao Cookies\",\"ingredients\":[{\"name\":\"Almond Flour\"}],\"claims\":[],\"composition\":{\"energyKcal\":552.0,\"proteinG\":21.4}}";

        ProductExtractionDto textDto = new ProductExtractionDto(
                "Almond Flour & Cacao Cookies",
                Collections.emptyList(),
                List.of(new com.truelabelai.truelabel_ai.dto.extraction.ExtractedClaimDto("7.8g Protein Per Cookie", "PROTEIN")),
                null
        );
        ProductExtractionDto visionDto = new ProductExtractionDto(
                "Almond Flour & Cacao Cookies",
                List.of(new com.truelabelai.truelabel_ai.dto.extraction.ExtractedIngredientDto("Almond Flour", null, null)),
                Collections.emptyList(),
                new com.truelabelai.truelabel_ai.dto.extraction.ExtractedCompositionDto(
                        "PER_100G", "35g", 5.0, 552.0, 21.4, 25.7, 8.6, null, 40.9, null, null, null, null, null)
        );

        when(productRepository.findBySourceUrl(url)).thenReturn(Optional.empty());
        when(webPageFetchService.fetchHtml(url)).thenReturn(html);
        when(htmlExtractionService.extractProductContext(html, url)).thenReturn(
                new HtmlExtractionService.ExtractedWebPage(
                        "Page Title: Almond Flour & Cacao Cookies",
                        List.of("https://cdn.example.com/nutrition-label.jpg")
                )
        );
        when(geminiApiClient.generateContent(anyString())).thenReturn(textJson);
        when(parserService.parseExtraction(textJson)).thenReturn(textDto);
        when(webPageFetchService.fetchImage("https://cdn.example.com/nutrition-label.jpg"))
                .thenReturn(Optional.of(new WebPageFetchService.FetchedImage("image/jpeg", new byte[]{1, 2, 3})));
        when(geminiApiClient.generateContentWithVision(anyString(), anyList())).thenReturn(visionJson);
        when(parserService.parseExtraction(visionJson)).thenReturn(visionDto);

        when(parserService.extractProductName(any(ProductExtractionDto.class))).thenReturn("Almond Flour & Cacao Cookies");
        when(parserService.extractIngredients(any(ProductExtractionDto.class))).thenAnswer(inv -> {
            ProductExtractionDto d = inv.getArgument(0);
            if (d.ingredients() == null || d.ingredients().isEmpty()) return Collections.emptyList();
            return List.of(Ingredient.builder().name("Almond Flour").orderIndex(1).build());
        });
        when(parserService.extractClaims(any(ProductExtractionDto.class))).thenReturn(List.of(com.truelabelai.truelabel_ai.model.Claim.builder().text("7.8g Protein Per Cookie").category("PROTEIN").build()));
        when(parserService.extractComposition(any(ProductExtractionDto.class))).thenAnswer(inv -> {
            ProductExtractionDto d = inv.getArgument(0);
            if (d.composition() == null) return null;
            return Composition.builder().energyKcal(552.0).proteinG(21.4).build();
        });
        when(parserService.extractMayContain(any(ProductExtractionDto.class))).thenReturn(Collections.emptyList());
        when(parserService.extractCategory(any(ProductExtractionDto.class))).thenReturn("cookies");
        when(productRepository.findByContentHash(anyString())).thenReturn(Optional.empty());
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(inv -> {
            Product p = inv.getArgument(0);
            p.setId(99L);
            return p;
        });

        UploadResult result = productService.processProductUrl(url);

        assertTrue(result.created());
        assertEquals(99L, result.product().getId());
        assertEquals(1, result.product().getIngredients().size());
        assertEquals("Almond Flour", result.product().getIngredients().get(0).getName());
        assertEquals(552.0, result.product().getComposition().getEnergyKcal());
        verify(webPageFetchService).fetchImage("https://cdn.example.com/nutrition-label.jpg");
        verify(geminiApiClient).generateContentWithVision(anyString(), anyList());
    }

    @Test
    @DisplayName("processProductUrl enriches Shopify product via /products/<handle>.json gallery images and refreshes partial cached URL")
    void testProcessProductUrlShopifyJsonAndPartialRefresh() {
        String url = "https://eatanytime.in/products/almond-flour-cacao-cookies";
        String html = "<html><head><title>Almond Cookies</title></head><body><script src=\"https://cdn.shopify.com/app.js\"></script></body></html>";
        String shopifyJson = """
                {
                  "product": {
                    "title": "Almond Flour & Cacao Cookies",
                    "product_type": "cookies",
                    "body_html": "<p>Almond Flour 58%</p>",
                    "images": [
                      {"src": "https://eatanytime.in/cdn/shop/files/front.jpg"},
                      {"src": "https://eatanytime.in/cdn/shop/files/nutrition-table.jpg"}
                    ]
                  }
                }
                """;
        String textJson = "{\"productName\":\"Almond Flour & Cacao Cookies\",\"ingredients\":[{\"name\":\"Almond Flour\"}],\"claims\":[],\"composition\":null}";
        String visionJson = "{\"productName\":\"Almond Flour & Cacao Cookies\",\"ingredients\":[{\"name\":\"Almond Flour\"}],\"claims\":[],\"composition\":{\"energyKcal\":552.0,\"proteinG\":21.4}}";

        Product partialExisting = Product.builder()
                .id(77L)
                .productName("Almond Flour & Cacao Cookies")
                .inputType(InputType.URL)
                .sourceUrl(url)
                .ingredients(List.of(Ingredient.builder().name("Almond Flour").orderIndex(1).build()))
                .composition(null)
                .build();

        ProductExtractionDto textDto = new ProductExtractionDto(
                "Almond Flour & Cacao Cookies",
                List.of(new com.truelabelai.truelabel_ai.dto.extraction.ExtractedIngredientDto("Almond Flour", null, null)),
                Collections.emptyList(),
                null
        );
        ProductExtractionDto visionDto = new ProductExtractionDto(
                "Almond Flour & Cacao Cookies",
                List.of(new com.truelabelai.truelabel_ai.dto.extraction.ExtractedIngredientDto("Almond Flour", null, null)),
                Collections.emptyList(),
                new com.truelabelai.truelabel_ai.dto.extraction.ExtractedCompositionDto(
                        "PER_100G", "35g", 5.0, 552.0, 21.4, 25.7, 8.6, null, 40.9, null, null, null, null, null)
        );

        when(productRepository.findBySourceUrl(url)).thenReturn(Optional.of(partialExisting));
        when(productRepository.findById(77L)).thenReturn(Optional.of(partialExisting));
        when(productRepository.findByContentHash(anyString())).thenReturn(Optional.empty());
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        when(webPageFetchService.fetchHtml(url)).thenReturn(html);
        when(htmlExtractionService.extractProductContext(html, url)).thenReturn(
                new HtmlExtractionService.ExtractedWebPage("Page Title: Almond Cookies", List.of())
        );
        when(webPageFetchService.fetchJson("https://eatanytime.in/products/almond-flour-cacao-cookies.json"))
                .thenReturn(Optional.of(shopifyJson));
        when(geminiApiClient.generateContent(anyString())).thenReturn(textJson);
        when(parserService.parseExtraction(textJson)).thenReturn(textDto);
        when(webPageFetchService.fetchImage("https://eatanytime.in/cdn/shop/files/front.jpg"))
                .thenReturn(Optional.of(new WebPageFetchService.FetchedImage("image/jpeg", new byte[]{1, 2, 3})));
        when(webPageFetchService.fetchImage("https://eatanytime.in/cdn/shop/files/nutrition-table.jpg"))
                .thenReturn(Optional.of(new WebPageFetchService.FetchedImage("image/jpeg", new byte[]{4, 5, 6})));
        when(geminiApiClient.generateContentWithVision(anyString(), anyList())).thenReturn(visionJson);
        when(parserService.parseExtraction(visionJson)).thenReturn(visionDto);

        when(parserService.extractProductName(any(ProductExtractionDto.class))).thenReturn("Almond Flour & Cacao Cookies");
        when(parserService.extractIngredients(any(ProductExtractionDto.class))).thenReturn(
                List.of(Ingredient.builder().name("Almond Flour").orderIndex(1).build())
        );
        when(parserService.extractClaims(any(ProductExtractionDto.class))).thenReturn(Collections.emptyList());
        when(parserService.extractComposition(any(ProductExtractionDto.class))).thenAnswer(inv -> {
            ProductExtractionDto d = inv.getArgument(0);
            if (d.composition() == null) return null;
            return Composition.builder().energyKcal(552.0).proteinG(21.4).build();
        });
        when(parserService.extractMayContain(any(ProductExtractionDto.class))).thenReturn(Collections.emptyList());
        when(parserService.extractCategory(any(ProductExtractionDto.class))).thenReturn("cookies");

        UploadResult result = productService.processProductUrl(url, true);

        assertFalse(result.created());
        assertEquals(77L, result.product().getId());
        assertEquals(552.0, result.product().getComposition().getEnergyKcal());
        verify(webPageFetchService).fetchImage("https://eatanytime.in/cdn/shop/files/nutrition-table.jpg");
    }
}
