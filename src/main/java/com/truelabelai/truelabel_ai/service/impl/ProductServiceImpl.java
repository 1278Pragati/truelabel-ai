package com.truelabelai.truelabel_ai.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.client.GeminiApiClient;
import com.truelabelai.truelabel_ai.dto.request.ProductUpdateRequest;
import com.truelabelai.truelabel_ai.dto.response.DataCompleteness;
import com.truelabelai.truelabel_ai.dto.response.PageResponse;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.dto.response.ProductResponse;
import com.truelabelai.truelabel_ai.dto.response.ProductSummary;
import com.truelabelai.truelabel_ai.dto.response.UploadResult;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.exception.*;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import com.truelabelai.truelabel_ai.repository.AiReportRepository;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.ProductSpecs;
import com.truelabelai.truelabel_ai.dto.extraction.ProductExtractionDto;
import com.truelabelai.truelabel_ai.service.*;
import com.truelabelai.truelabel_ai.util.BarcodeValidator;
import com.truelabelai.truelabel_ai.util.ContentHasher;
import com.truelabelai.truelabel_ai.validator.UrlSafetyValidator;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
public class ProductServiceImpl implements ProductService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "productName", "createdAt");

    private final OcrService ocrService;
    private final ExtractionParserService parserService;
    private final ExtractionValidationService validationService;
    private final ProductValidator productValidator;
    private final BarcodeLookupService barcodeLookupService;
    private final InsightsService insightsService;
    private final ProductRepository productRepository;
    private final AiReportRepository aiReportRepository;
    private final ScanHistoryService scanHistoryService;
    private final WebPageFetchService webPageFetchService;
    private final HtmlExtractionService htmlExtractionService;
    private final GeminiApiClient geminiApiClient;
    private final UrlSafetyValidator urlSafetyValidator;
    private final ProductPersistenceService productPersistenceService;
    private final NutritionNormalizer nutritionNormalizer = new NutritionNormalizer();
    private final ObjectMapper jsonMapper = new ObjectMapper();

    @Autowired
    public ProductServiceImpl(
            OcrService ocrService,
            ExtractionParserService parserService,
            ExtractionValidationService validationService,
            ProductValidator productValidator,
            BarcodeLookupService barcodeLookupService,
            InsightsService insightsService,
            ProductRepository productRepository,
            AiReportRepository aiReportRepository,
            ScanHistoryService scanHistoryService,
            WebPageFetchService webPageFetchService,
            HtmlExtractionService htmlExtractionService,
            GeminiApiClient geminiApiClient,
            UrlSafetyValidator urlSafetyValidator,
            ProductPersistenceService productPersistenceService) {
        this.ocrService = ocrService;
        this.parserService = parserService;
        this.validationService = validationService;
        this.productValidator = productValidator;
        this.barcodeLookupService = barcodeLookupService;
        this.insightsService = insightsService;
        this.productRepository = productRepository;
        this.aiReportRepository = aiReportRepository;
        this.scanHistoryService = scanHistoryService;
        this.webPageFetchService = webPageFetchService;
        this.htmlExtractionService = htmlExtractionService;
        this.geminiApiClient = geminiApiClient;
        this.urlSafetyValidator = urlSafetyValidator;
        this.productPersistenceService = productPersistenceService;
    }

    public ProductServiceImpl(
            OcrService ocrService,
            ExtractionParserService parserService,
            ExtractionValidationService validationService,
            ProductValidator productValidator,
            BarcodeLookupService barcodeLookupService,
            InsightsService insightsService,
            ProductRepository productRepository,
            AiReportRepository aiReportRepository,
            ScanHistoryService scanHistoryService,
            WebPageFetchService webPageFetchService,
            HtmlExtractionService htmlExtractionService,
            GeminiApiClient geminiApiClient,
            UrlSafetyValidator urlSafetyValidator) {
        this(ocrService, parserService, validationService, productValidator, barcodeLookupService,
             insightsService, productRepository, aiReportRepository, scanHistoryService,
             webPageFetchService, htmlExtractionService, geminiApiClient, urlSafetyValidator,
             new ProductPersistenceServiceImpl(productRepository, aiReportRepository));
    }

    @Override
    public UploadResult processProductImage(MultipartFile image) {
        return processProductImages(image != null ? List.of(image) : List.of());
    }

    @Override
    public UploadResult processProductImages(List<MultipartFile> images) {
        // 1. OCR Extraction (OUTSIDE TX)
        String rawOcrText = (images != null && images.size() == 1)
                ? ocrService.extractText(images.get(0))
                : ocrService.extractText(images);

        // 2. Structured Parsing (OUTSIDE TX) - parse once and pass dto
        ProductExtractionDto dto = parserService.parseExtraction(rawOcrText);
        String productName = parserService.extractProductName(dto);
        List<Ingredient> ingredients = parserService.extractIngredients(dto);
        List<Claim> claims = parserService.extractClaims(dto);
        Composition composition = parserService.extractComposition(dto);
        List<String> mayContain = parserService.extractMayContain(dto);
        String category = parserService.extractCategory(dto);

        // 3. Domain Validation against Hallucinations/Invalid Data (keeps upload; logs on failure)
        validationService.validateDomainData(productName, ingredients, claims, composition);
        try {
            productValidator.validate(ingredients, claims, composition);
        } catch (ValidationFailedException e) {
            log.warn("ProductValidator detected anomaly during image upload for '{}': {}", productName, e.getMessage());
        }

        // Hash after parsing
        String contentHash = ContentHasher.hash(productName, ingredients, composition);

        // 4. Entity Construction & Persistence (INSIDE short TX via persistence service)
        Product product = Product.builder()
                .productName(productName)
                .inputType(InputType.IMAGE)
                .contentHash(contentHash)
                .rawOcrText(rawOcrText)
                .ingredients(ingredients)
                .claims(claims)
                .composition(composition)
                .mayContain(mayContain)
                .category(category)
                .categoryNormalized(com.truelabelai.truelabel_ai.util.CategoryNormalizer.normalize(category))
                .build();

        ProductPersistenceService.PersistedProduct result =
                productPersistenceService.persistImageProduct(product, contentHash);
        return new UploadResult(mapToResponse(result.product()), result.isNew());
    }

    @Override
    public UploadResult processBarcode(String barcode) {
        if (barcode == null) {
            throw new ValidationFailedException("Barcode must not be null or blank");
        }
        String trimmedBarcode = barcode.trim();
        BarcodeValidator.isValid(trimmedBarcode);

        Optional<Product> existingOpt = productPersistenceService.findByBarcode(trimmedBarcode);
        if (existingOpt.isPresent()) {
            return new UploadResult(mapToResponse(existingOpt.get()), false);
        }

        Product product = barcodeLookupService.lookup(trimmedBarcode)
                .orElseThrow(() -> new BarcodeNotFoundException("Barcode not found in Open Food Facts"));
        product.setBarcode(trimmedBarcode);

        try {
            productValidator.validate(product.getIngredients(), product.getClaims(), product.getComposition());
        } catch (ValidationFailedException e) {
            log.warn("ProductValidator detected anomaly for barcode '{}': {}", trimmedBarcode, e.getMessage());
        }

        String contentHash = ContentHasher.hash(product.getProductName(), product.getIngredients(), product.getComposition());
        product.setContentHash(contentHash);

        ProductPersistenceService.PersistedProduct result =
                productPersistenceService.persistBarcodeProduct(product, trimmedBarcode, contentHash);
        return new UploadResult(mapToResponse(result.product()), result.isNew());
    }

    @Override
    public UploadResult processBarcodeLabelImage(String barcode, MultipartFile image) {
        return processBarcodeLabelImages(barcode, image != null ? List.of(image) : List.of());
    }

    @Override
    public UploadResult processBarcodeLabelImages(String barcode, List<MultipartFile> images) {
        if (barcode == null) {
            throw new ValidationFailedException("Barcode must not be null or blank");
        }
        String trimmedBarcode = barcode.trim();
        BarcodeValidator.isValid(trimmedBarcode);

        // 1. If product with that barcode already exists and is complete, return it (200)
        Optional<Product> existingBarcodeProductOpt = productPersistenceService.findByBarcode(trimmedBarcode);
        if (existingBarcodeProductOpt.isPresent() && DataCompleteness.isComplete(existingBarcodeProductOpt.get())) {
            return new UploadResult(mapToResponse(existingBarcodeProductOpt.get()), false);
        }

        // 2. Otherwise run the existing image pipeline (OCR -> parse -> validate -> hash) OUTSIDE TX
        String rawOcrText = (images != null && images.size() == 1)
                ? ocrService.extractText(images.get(0))
                : ocrService.extractText(images);
        ProductExtractionDto dto = parserService.parseExtraction(rawOcrText);
        String productName = parserService.extractProductName(dto);
        List<Ingredient> ingredients = parserService.extractIngredients(dto);
        List<Claim> claims = parserService.extractClaims(dto);
        Composition composition = parserService.extractComposition(dto);
        List<String> mayContain = parserService.extractMayContain(dto);
        String category = parserService.extractCategory(dto);

        // For the barcode label-image flow, the name should come from the existing barcode product if present
        if (existingBarcodeProductOpt.isPresent()) {
            String existingName = existingBarcodeProductOpt.get().getProductName();
            if (existingName != null && !existingName.isBlank() && !"Unknown Product".equalsIgnoreCase(existingName.trim())) {
                if (productName == null || productName.isBlank() || "Unknown Product".equalsIgnoreCase(productName.trim())) {
                    productName = existingName;
                }
            }
        }

        validationService.validateDomainData(productName, ingredients, claims, composition);
        try {
            productValidator.validate(ingredients, claims, composition);
        } catch (ValidationFailedException e) {
            log.warn("ProductValidator detected anomaly during barcode label-image upload for '{}': {}", productName, e.getMessage());
        }

        String contentHash = ContentHasher.hash(productName, ingredients, composition);

        ProductPersistenceService.PersistedProduct result = productPersistenceService.persistBarcodeLabelImage(
                trimmedBarcode, productName, rawOcrText, ingredients, claims, composition,
                mayContain, category, contentHash
        );
        return new UploadResult(mapToResponse(result.product()), result.isNew());
    }

    @Override
    public ProductResponse supplementProductWithImages(Long productId, List<MultipartFile> images) {
        if (productRepository.findById(productId).isEmpty()) {
            throw new ResourceNotFoundException("Product not found with id: " + productId);
        }

        String rawOcrText = (images != null && images.size() == 1)
                ? ocrService.extractText(images.get(0))
                : ocrService.extractText(images);

        ProductExtractionDto dto = parserService.parseExtraction(rawOcrText);
        String productName = parserService.extractProductName(dto);
        List<Ingredient> ingredients = parserService.extractIngredients(dto);
        List<Claim> claims = parserService.extractClaims(dto);
        Composition composition = parserService.extractComposition(dto);
        List<String> mayContain = parserService.extractMayContain(dto);
        String category = parserService.extractCategory(dto);

        validationService.validateDomainData(productName, ingredients, claims, composition);
        try {
            productValidator.validate(ingredients, claims, composition);
        } catch (ValidationFailedException e) {
            log.warn("ProductValidator detected anomaly during supplemental upload for product {}: {}", productId, e.getMessage());
        }

        Product updated = productPersistenceService.supplementProduct(
                productId, productName, rawOcrText, ingredients, claims, composition, mayContain, category
        );
        return mapToResponse(updated);
    }

    @Override
    public UploadResult processProductUrl(String rawUrl) {
        return processProductUrl(rawUrl, false);
    }

    @Override
    public UploadResult processProductUrl(String rawUrl, boolean refresh) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new UrlNotAllowedException("URL must not be null or blank");
        }

        // 1. Validate raw URL safety (SSRF defense: scheme, credentials, IP, etc.)
        urlSafetyValidator.validateUrl(rawUrl);

        // 2. URL Normalization
        String normalizedUrl = UrlSafetyValidator.normalizeUrl(rawUrl);

        // 3. Re-validate normalized URL safety
        urlSafetyValidator.validateUrl(normalizedUrl);

        // 3. URL Deduplication: check if product with normalized URL already exists (unless refresh=true)
        Optional<Product> existingUrlProduct = productPersistenceService.findBySourceUrl(normalizedUrl);
        if (existingUrlProduct.isPresent() && !refresh) {
            return new UploadResult(mapToResponse(existingUrlProduct.get()), false);
        }

        // 4. Fetch Web Page HTML (re-validates SSRF on all redirects, checks timeouts and 2MB limit)
        String html = webPageFetchService.fetchHtml(normalizedUrl);

        // 5. Extract Structured Context & Candidate Product Images from HTML
        HtmlExtractionService.ExtractedWebPage webContext = htmlExtractionService.extractProductContext(html, normalizedUrl);
        String extractedText = webContext.textContext();
        List<String> candidateImageUrls = new ArrayList<>(
                webContext.candidateImageUrls() != null ? webContext.candidateImageUrls() : List.of()
        );

        // 5a. If this looks like a Shopify product page (/products/<handle>), fetch /products/<handle>.json
        // which yields exact product-only gallery images (no theme/upsell clutter) and clean body_html.
        ShopifyProductPayload shopifyPayload = tryFetchShopifyProductJson(normalizedUrl, html);
        if (shopifyPayload != null) {
            if (shopifyPayload.textSnippet() != null && !shopifyPayload.textSnippet().isBlank()) {
                extractedText = "Shopify Product Data:\n" + shopifyPayload.textSnippet() + "\n\n"
                        + (extractedText != null ? extractedText : "");
                if (extractedText.length() > 20000) {
                    extractedText = extractedText.substring(0, 20000);
                }
            }
            if (!shopifyPayload.imageUrls().isEmpty()) {
                Set<String> ordered = new LinkedHashSet<>(shopifyPayload.imageUrls());
                ordered.addAll(candidateImageUrls);
                candidateImageUrls = new ArrayList<>(ordered);
            }
        }

        // 6. Query Gemini with extracted text context
        String rawExtractionJson = null;
        ProductExtractionDto dto = null;
        if (extractedText != null && !extractedText.isBlank()) {
            String prompt = buildUrlExtractionPrompt(extractedText, 0);
            rawExtractionJson = geminiApiClient.generateContent(prompt);
            dto = parserService.parseExtraction(rawExtractionJson);
        }

        // 6b. If ingredients or nutrition composition are missing/incomplete and the page has product gallery images
        // (e.g. Shopify/D2C pages where nutrition table & ingredients live in product photos), fetch up to 6 images
        // safely, resize large ones, and run multimodal Gemini Vision combining HTML context + product images.
        boolean needsImageEnrichment = dto == null
                || parserService.extractIngredients(dto).isEmpty()
                || isCompositionIncomplete(parserService.extractComposition(dto));

        if (needsImageEnrichment && !candidateImageUrls.isEmpty()) {
            List<GeminiApiClient.VisionImage> downloadedImages = new ArrayList<>();
            for (String imgUrl : candidateImageUrls) {
                if (downloadedImages.size() >= 6) break;
                webPageFetchService.fetchImage(imgUrl).ifPresent(img ->
                        downloadedImages.add(downscaleImageIfNeeded(img.mimeType(), img.bytes()))
                );
            }
            if (!downloadedImages.isEmpty()) {
                log.info("Enriching URL ingestion for {} with {} product gallery image(s) via Gemini Vision",
                        normalizedUrl, downloadedImages.size());
                String visionPrompt = buildUrlExtractionPrompt(
                        extractedText != null ? extractedText : "",
                        downloadedImages.size()
                );
                String visionJson = geminiApiClient.generateContentWithVision(visionPrompt, downloadedImages);
                ProductExtractionDto visionDto = parserService.parseExtraction(visionJson);
                dto = mergeDtos(dto, visionDto);
                rawExtractionJson = (rawExtractionJson == null)
                        ? visionJson
                        : rawExtractionJson + "\n\n--- PRODUCT IMAGE VISION EXTRACTION ---\n" + visionJson;
            }
        }

        if (dto == null) {
            throw new InsufficientLabelDataException("No usable food label data could be extracted from the web page");
        }

        // 7. Structured Parsing (reusing ExtractionParserService) - parse once and pass dto
        String productName = parserService.extractProductName(dto);
        List<Ingredient> ingredients = parserService.extractIngredients(dto);
        List<Claim> claims = parserService.extractClaims(dto);
        Composition composition = parserService.extractComposition(dto);
        List<String> mayContain = parserService.extractMayContain(dto);
        String category = parserService.extractCategory(dto);

        // Check if extracted data is sufficient / usable
        boolean hasName = productName != null && !productName.isBlank() && !"Unknown Product".equalsIgnoreCase(productName.trim());
        boolean hasIngredients = ingredients != null && !ingredients.isEmpty();
        boolean hasComposition = composition != null && !isCompositionEmpty(composition);

        if (!hasName && !hasIngredients && !hasComposition) {
            throw new InsufficientLabelDataException("No usable food label data could be extracted from the web page");
        }

        // 8. Domain Validation against Hallucinations/Invalid Data
        validationService.validateDomainData(productName, ingredients, claims, composition);
        try {
            productValidator.validate(ingredients, claims, composition);
        } catch (ValidationFailedException e) {
            log.warn("ProductValidator detected anomaly during URL ingestion for '{}': {}", productName, e.getMessage());
        }

        if (existingUrlProduct.isPresent()) {
            Product enriched = productPersistenceService.supplementProduct(
                    existingUrlProduct.get().getId(),
                    productName,
                    rawExtractionJson,
                    ingredients,
                    claims,
                    composition,
                    mayContain,
                    category
            );
            return new UploadResult(mapToResponse(enriched), false);
        }

        // 9. Hash Deduplication
        String contentHash = ContentHasher.hash(productName, ingredients, composition);

        // 10. Persistence (INSIDE short TX via persistence service)
        Product product = Product.builder()
                .productName(productName)
                .inputType(InputType.URL)
                .sourceUrl(normalizedUrl)
                .contentHash(contentHash)
                .rawOcrText(rawExtractionJson)
                .ingredients(ingredients)
                .claims(claims)
                .composition(composition)
                .mayContain(mayContain)
                .category(category)
                .categoryNormalized(com.truelabelai.truelabel_ai.util.CategoryNormalizer.normalize(category))
                .build();

        ProductPersistenceService.PersistedProduct result =
                productPersistenceService.persistUrlProduct(normalizedUrl, contentHash, product);
        return new UploadResult(mapToResponse(result.product()), result.isNew());
    }

    private record ShopifyProductPayload(String textSnippet, List<String> imageUrls) {}

    private ShopifyProductPayload tryFetchShopifyProductJson(String normalizedUrl, String html) {
        if (html == null) return null;
        String lowerHtml = html.toLowerCase(Locale.ROOT);
        boolean isShopify = lowerHtml.contains("cdn.shopify.com")
                || lowerHtml.contains("/cdn/shop/")
                || lowerHtml.contains("shopify.shop");
        if (!isShopify) return null;

        try {
            URI uri = URI.create(normalizedUrl);
            String path = uri.getPath();
            if (path == null || !path.contains("/products/")) return null;
            int idx = path.indexOf("/products/");
            String after = path.substring(idx + "/products/".length());
            int slash = after.indexOf('/');
            String handle = (slash >= 0 ? after.substring(0, slash) : after).trim();
            if (handle.isBlank() || handle.endsWith(".json")) return null;

            String jsonUrl = uri.getScheme() + "://" + uri.getHost()
                    + (uri.getPort() != -1 ? ":" + uri.getPort() : "")
                    + "/products/" + handle + ".json";

            Optional<String> jsonOpt = webPageFetchService.fetchJson(jsonUrl);
            if (jsonOpt.isEmpty()) return null;

            JsonNode root = jsonMapper.readTree(jsonOpt.get());
            JsonNode productNode = root.path("product");
            if (productNode.isMissingNode() || !productNode.isObject()) return null;

            StringBuilder text = new StringBuilder();
            if (productNode.hasNonNull("title")) {
                text.append("Title: ").append(productNode.get("title").asText()).append("\n");
            }
            if (productNode.hasNonNull("product_type")) {
                text.append("Type: ").append(productNode.get("product_type").asText()).append("\n");
            }
            if (productNode.hasNonNull("body_html")) {
                String bodyHtml = productNode.get("body_html").asText();
                String plain = Jsoup.parse(bodyHtml).text().replaceAll("\\s+", " ").trim();
                if (!plain.isBlank()) {
                    text.append("Description: ").append(plain).append("\n");
                }
            }

            List<String> images = new ArrayList<>();
            JsonNode imagesNode = productNode.path("images");
            if (imagesNode.isArray()) {
                for (JsonNode imgNode : imagesNode) {
                    if (imgNode.hasNonNull("src")) {
                        String src = imgNode.get("src").asText().trim();
                        if (src.startsWith("//")) src = "https:" + src;
                        if (src.startsWith("http://") || src.startsWith("https://")) {
                            images.add(src);
                        }
                    }
                }
            }
            return new ShopifyProductPayload(text.toString().trim(), images);
        } catch (Exception e) {
            log.debug("Shopify JSON enrichment skipped for {}: {}", normalizedUrl, e.getMessage());
            return null;
        }
    }

    private GeminiApiClient.VisionImage downscaleImageIfNeeded(String mimeType, byte[] rawBytes) {
        if (rawBytes == null || rawBytes.length <= 650_000) {
            return new GeminiApiClient.VisionImage(mimeType, rawBytes);
        }
        try {
            BufferedImage original = ImageIO.read(new ByteArrayInputStream(rawBytes));
            if (original == null) {
                return new GeminiApiClient.VisionImage(mimeType, rawBytes);
            }
            int w = original.getWidth();
            int h = original.getHeight();
            int maxSide = 1400;
            int targetW = w;
            int targetH = h;
            if (w > maxSide || h > maxSide) {
                double ratio = (double) w / (double) h;
                if (w >= h) {
                    targetW = maxSide;
                    targetH = Math.max(1, (int) Math.round(maxSide / ratio));
                } else {
                    targetH = maxSide;
                    targetW = Math.max(1, (int) Math.round(maxSide * ratio));
                }
            }

            BufferedImage rgbImage = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2d = rgbImage.createGraphics();
            g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2d.setColor(Color.WHITE);
            g2d.fillRect(0, 0, targetW, targetH);
            g2d.drawImage(original, 0, 0, targetW, targetH, null);
            g2d.dispose();

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.82f);
            try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(baos)) {
                writer.setOutput(out);
                writer.write(null, new IIOImage(rgbImage, null, null), param);
            } finally {
                writer.dispose();
            }
            byte[] compressed = baos.toByteArray();
            if (compressed.length > 0 && compressed.length < rawBytes.length) {
                return new GeminiApiClient.VisionImage("image/jpeg", compressed);
            }
        } catch (Exception e) {
            log.debug("Image downscale skipped, using original image: {}", e.getMessage());
        }
        return new GeminiApiClient.VisionImage(mimeType, rawBytes);
    }

    private String buildUrlExtractionPrompt(String extractedText, int imageCount) {
        String imageNote = imageCount > 0
                ? "Also carefully inspect the " + imageCount + " attached product image(s) (which often contain the back-of-pack ingredients list, nutrition facts table, and front-of-pack claims). Combine information from BOTH the web page text and the images into one complete JSON response.\n"
                : "";
        return """
                You are a label extraction and parsing engine for food products.
                Analyze the following food product web page content (including title, metadata, JSON-LD, embedded product JSON, and page text).
                """ + imageNote + """
                Extract the food product name, short generic English category (e.g. 'instant noodles', 'potato chips', 'breakfast cereal', 'cookies', or null if unclear), complete ordered ingredients list with percentages (if declared), front-of-pack nutritional/marketing claims with category (PROTEIN, SUGAR, FIBRE, FAT, GENERAL), complete nutritional composition with explicit 'basis' ('PER_100G' or 'PER_SERVING'; prefer the 'per 100g' column when both exist; servingSize must still be filled if printed), and any 'may contain / traces of / made in a facility that processes' allergen statements as a list of allergen names in 'mayContain' (or empty array if none).

                CRITICAL RULES:
                1. Do NOT invent or hallucinate values. If a field or nutrient is missing or not declared, return null.
                2. Return ONLY valid JSON matching this exact structure:
                {
                  "productName": "Extracted product title or null",
                  "category": "short generic English product type e.g. cookies, or null",
                  "ingredients": [
                    {
                      "name": "Ingredient Name",
                      "quantity": "Quantity if visible or null",
                      "percentage": 10.5
                    }
                  ],
                  "claims": [
                    {
                      "text": "Claim text as printed",
                      "category": "PROTEIN"
                    }
                  ],
                  "mayContain": [
                    "peanuts",
                    "tree nuts"
                  ],
                  "composition": {
                    "basis": "PER_100G",
                    "servingSize": "30g",
                    "servingsPerPackage": 10.0,
                    "energyKcal": 150.0,
                    "proteinG": 5.0,
                    "carbohydratesG": 20.0,
                    "totalSugarG": 2.0,
                    "addedSugarG": 0.0,
                    "totalFatG": 5.0,
                    "saturatedFatG": 1.0,
                    "transFatG": 0.0,
                    "fibreG": 3.0,
                    "sodiumMg": 120.0,
                    "additionalNutrients": {
                      "Vitamin C": "10mg"
                    }
                  }
                }

                Web Page Content:
                """ + extractedText;
    }

    private boolean isCompositionIncomplete(Composition c) {
        if (isCompositionEmpty(c)) return true;
        return c.getEnergyKcal() == null || c.getProteinG() == null
                || c.getTotalFatG() == null || c.getCarbohydratesG() == null
                || (c.getTotalSugarG() == null && c.getAddedSugarG() == null);
    }

    private ProductExtractionDto mergeDtos(ProductExtractionDto base, ProductExtractionDto vision) {
        if (base == null) return vision;
        if (vision == null) return base;

        String name = (!isBlankOrUnknown(base.productName()) && isBlankOrUnknown(vision.productName()))
                ? base.productName()
                : (!isBlankOrUnknown(vision.productName()) && isBlankOrUnknown(base.productName()))
                    ? vision.productName()
                    : (base.productName() != null ? base.productName() : vision.productName());

        String category = (base.category() != null && !base.category().isBlank()) ? base.category() : vision.category();

        var ingredients = (vision.ingredients() != null && !vision.ingredients().isEmpty())
                ? vision.ingredients()
                : base.ingredients();

        Map<String, com.truelabelai.truelabel_ai.dto.extraction.ExtractedClaimDto> mergedClaims = new LinkedHashMap<>();
        if (base.claims() != null) {
            base.claims().forEach(c -> {
                if (c != null && c.text() != null && !c.text().isBlank()) {
                    mergedClaims.putIfAbsent(c.text().trim().toLowerCase(Locale.ROOT), c);
                }
            });
        }
        if (vision.claims() != null) {
            vision.claims().forEach(c -> {
                if (c != null && c.text() != null && !c.text().isBlank()) {
                    mergedClaims.putIfAbsent(c.text().trim().toLowerCase(Locale.ROOT), c);
                }
            });
        }

        Map<String, String> mergedMayContain = new LinkedHashMap<>();
        if (base.mayContain() != null) {
            base.mayContain().forEach(m -> {
                if (m != null && !m.isBlank()) mergedMayContain.putIfAbsent(m.trim().toLowerCase(Locale.ROOT), m.trim());
            });
        }
        if (vision.mayContain() != null) {
            vision.mayContain().forEach(m -> {
                if (m != null && !m.isBlank()) mergedMayContain.putIfAbsent(m.trim().toLowerCase(Locale.ROOT), m.trim());
            });
        }

        var comp = mergeExtractionCompositions(base.composition(), vision.composition());
        return new ProductExtractionDto(
                name,
                ingredients,
                new ArrayList<>(mergedClaims.values()),
                comp,
                new ArrayList<>(mergedMayContain.values()),
                category
        );
    }

    private boolean isBlankOrUnknown(String s) {
        return s == null || s.isBlank() || "Unknown Product".equalsIgnoreCase(s.trim());
    }

    private com.truelabelai.truelabel_ai.dto.extraction.ExtractedCompositionDto mergeExtractionCompositions(
            com.truelabelai.truelabel_ai.dto.extraction.ExtractedCompositionDto a,
            com.truelabelai.truelabel_ai.dto.extraction.ExtractedCompositionDto b) {
        if (a == null) return b;
        if (b == null) return a;
        // Prefer whichever has more populated nutrient fields as primary (typically the label image vision extraction)
        int aCount = countPopulatedNutrients(a);
        int bCount = countPopulatedNutrients(b);
        var primary = bCount >= aCount ? b : a;
        var secondary = bCount >= aCount ? a : b;

        Map<String, Object> mergedExtra = new HashMap<>();
        if (secondary.additionalNutrients() != null) mergedExtra.putAll(secondary.additionalNutrients());
        if (primary.additionalNutrients() != null) mergedExtra.putAll(primary.additionalNutrients());

        return new com.truelabelai.truelabel_ai.dto.extraction.ExtractedCompositionDto(
                primary.basis() != null ? primary.basis() : secondary.basis(),
                primary.servingSize() != null ? primary.servingSize() : secondary.servingSize(),
                primary.servingsPerPackage() != null ? primary.servingsPerPackage() : secondary.servingsPerPackage(),
                primary.energyKcal() != null ? primary.energyKcal() : secondary.energyKcal(),
                primary.proteinG() != null ? primary.proteinG() : secondary.proteinG(),
                primary.carbohydratesG() != null ? primary.carbohydratesG() : secondary.carbohydratesG(),
                primary.totalSugarG() != null ? primary.totalSugarG() : secondary.totalSugarG(),
                primary.addedSugarG() != null ? primary.addedSugarG() : secondary.addedSugarG(),
                primary.totalFatG() != null ? primary.totalFatG() : secondary.totalFatG(),
                primary.saturatedFatG() != null ? primary.saturatedFatG() : secondary.saturatedFatG(),
                primary.transFatG() != null ? primary.transFatG() : secondary.transFatG(),
                primary.fibreG() != null ? primary.fibreG() : secondary.fibreG(),
                primary.sodiumMg() != null ? primary.sodiumMg() : secondary.sodiumMg(),
                mergedExtra.isEmpty() ? null : mergedExtra
        );
    }

    private int countPopulatedNutrients(com.truelabelai.truelabel_ai.dto.extraction.ExtractedCompositionDto c) {
        int count = 0;
        if (c.energyKcal() != null) count++;
        if (c.proteinG() != null) count++;
        if (c.carbohydratesG() != null) count++;
        if (c.totalSugarG() != null) count++;
        if (c.addedSugarG() != null) count++;
        if (c.totalFatG() != null) count++;
        if (c.saturatedFatG() != null) count++;
        if (c.transFatG() != null) count++;
        if (c.fibreG() != null) count++;
        if (c.sodiumMg() != null) count++;
        return count;
    }

    private boolean isCompositionEmpty(Composition c) {
        if (c == null) return true;
        return c.getEnergyKcal() == null && c.getProteinG() == null && c.getCarbohydratesG() == null
                && c.getTotalSugarG() == null && c.getTotalFatG() == null && c.getSodiumMg() == null;
    }

    private void mergePartialProduct(
            Product existing,
            String extractedName,
            String extractedRawOcrText,
            List<Ingredient> extractedIngredients,
            List<Claim> extractedClaims,
            Composition extractedComposition,
            List<String> extractedMayContain,
            String extractedCategory) {

        if ((existing.getProductName() == null || existing.getProductName().trim().isEmpty())
                && extractedName != null && !extractedName.trim().isEmpty()) {
            existing.setProductName(extractedName);
        }

        if ((existing.getCategory() == null || existing.getCategory().trim().isEmpty())
                && extractedCategory != null && !extractedCategory.trim().isEmpty()) {
            existing.setCategory(extractedCategory);
            existing.setCategoryNormalized(com.truelabelai.truelabel_ai.util.CategoryNormalizer.normalize(extractedCategory));
        }

        if ((existing.getRawOcrText() == null || existing.getRawOcrText().trim().isEmpty())
                && extractedRawOcrText != null && !extractedRawOcrText.trim().isEmpty()) {
            existing.setRawOcrText(extractedRawOcrText);
        }

        if ((existing.getIngredients() == null || existing.getIngredients().isEmpty())
                && extractedIngredients != null && !extractedIngredients.isEmpty()) {
            existing.setIngredients(extractedIngredients);
        }

        if ((existing.getClaims() == null || existing.getClaims().isEmpty())
                && extractedClaims != null && !extractedClaims.isEmpty()) {
            existing.setClaims(extractedClaims);
        }

        if ((existing.getMayContain() == null || existing.getMayContain().isEmpty())
                && extractedMayContain != null && !extractedMayContain.isEmpty()) {
            existing.setMayContain(extractedMayContain);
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

    @Override
    @Transactional(readOnly = true)
    public ProductResponse getProductById(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + id));
        return mapToResponse(product);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ProductSummary> getProducts(String name, InputType inputType, int page, int size, String sort) {
        int cappedSize = Math.min(Math.max(1, size), 100);
        int pageNumber = Math.max(0, page);

        Sort parsedSort = parseAndValidateSort(sort);
        Pageable pageable = PageRequest.of(pageNumber, cappedSize, parsedSort);

        Page<Product> productPage = productRepository.findAll(ProductSpecs.filterBy(name, inputType), pageable);

        List<ProductSummary> summaries = productPage.getContent().stream()
                .map(p -> new ProductSummary(
                        p.getId(),
                        p.getProductName(),
                        p.getInputType(),
                        p.getBarcode(),
                        p.getCreatedAt()
                ))
                .toList();

        return new PageResponse<>(
                summaries,
                productPage.getNumber(),
                productPage.getSize(),
                productPage.getTotalElements(),
                productPage.getTotalPages()
        );
    }

    @Override
    @Transactional
    public void deleteProduct(Long id) {
        if (!productRepository.existsById(id)) {
            throw new ResourceNotFoundException("Product not found with id: " + id);
        }
        scanHistoryService.deleteByProductId(id);
        aiReportRepository.deleteByProductId(id);
        productRepository.deleteById(id);
    }

    @Override
    @Transactional
    public ProductResponse updateProduct(Long id, ProductUpdateRequest request) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + id));

        // Apply non-null fields (null = unchanged)
        if (request.getProductName() != null) {
            product.setProductName(request.getProductName());
        }
        if (request.getIngredients() != null) {
            product.setIngredients(request.getIngredients());
        }
        if (request.getClaims() != null) {
            product.setClaims(request.getClaims());
        }
        if (request.getComposition() != null) {
            product.setComposition(request.getComposition());
        }
        if (request.getMayContain() != null) {
            product.setMayContain(request.getMayContain());
        }
        if (request.getCategory() != null) {
            product.setCategory(request.getCategory());
            product.setCategoryNormalized(com.truelabelai.truelabel_ai.util.CategoryNormalizer.normalize(request.getCategory()));
        }

        // Validate merged state
        productValidator.validate(product.getIngredients(), product.getClaims(), product.getComposition());

        // Recompute content hash
        String newHash = ContentHasher.hash(product.getProductName(), product.getIngredients(), product.getComposition());
        if (newHash != null) {
            Optional<Product> collision = productRepository.findByContentHash(newHash);
            if (collision.isPresent() && !collision.get().getId().equals(id)) {
                throw new ConflictException(
                        "A product with identical content already exists with id: " + collision.get().getId()
                );
            }
        }
        product.setContentHash(newHash);

        // AI report is stale after edit — delete it
        aiReportRepository.deleteByProductId(id);

        Product saved = productRepository.save(product);
        return mapToResponse(saved);
    }

    private Sort parseAndValidateSort(String sortParam) {
        if (sortParam == null || sortParam.trim().isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }

        String[] parts = sortParam.split(",");
        String property = parts[0].trim();

        if (!ALLOWED_SORT_FIELDS.contains(property)) {
            throw new ValidationFailedException("Invalid sort field: '" + property + "'. Allowed sort fields are: " + ALLOWED_SORT_FIELDS);
        }

        Sort.Direction direction = Sort.Direction.DESC;
        if (parts.length > 1 && "asc".equalsIgnoreCase(parts[1].trim())) {
            direction = Sort.Direction.ASC;
        }

        return Sort.by(direction, property);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductInsights getProductInsights(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + id));
        return insightsService.analyze(product);
    }

    private ProductResponse mapToResponse(Product product) {
        String dataSource = null;
        String attribution = null;
        if (product.getInputType() == InputType.BARCODE) {
            dataSource = "Open Food Facts";
            attribution = "Open Food Facts (ODbL)";
        }

        return ProductResponse.builder()
                .id(product.getId())
                .productName(product.getProductName())
                .inputType(product.getInputType())
                .barcode(product.getBarcode())
                .sourceUrl(product.getSourceUrl())
                .rawOcrText(product.getRawOcrText())
                .ingredients(product.getIngredients())
                .claims(product.getClaims())
                .composition(product.getComposition())
                .mayContain(product.getMayContain())
                .declaredAllergens(product.getDeclaredAllergens() != null ? product.getDeclaredAllergens() : new ArrayList<>())
                .category(product.getCategory())
                .dataSource(dataSource)
                .attribution(attribution)
                .createdAt(product.getCreatedAt())
                .updatedAt(product.getUpdatedAt())
                .dataCompleteness(DataCompleteness.compute(product))
                .build();
    }
}
