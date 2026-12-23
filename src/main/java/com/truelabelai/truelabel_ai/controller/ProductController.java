package com.truelabelai.truelabel_ai.controller;

import com.truelabelai.truelabel_ai.dto.request.ProductUpdateRequest;
import com.truelabelai.truelabel_ai.dto.request.ProductUrlRequest;
import com.truelabelai.truelabel_ai.dto.response.ErrorResponse;
import com.truelabelai.truelabel_ai.dto.response.PageResponse;
import com.truelabelai.truelabel_ai.dto.response.PersonalizedInsightsResponse;
import com.truelabelai.truelabel_ai.dto.response.ProductAlternativesResponse;
import com.truelabelai.truelabel_ai.dto.response.ProductComparisonResponse;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.dto.response.ProductResponse;
import com.truelabelai.truelabel_ai.dto.response.ProductSummary;
import com.truelabelai.truelabel_ai.dto.response.UploadResult;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.exception.InvalidImageException;
import com.truelabelai.truelabel_ai.service.AlternativesService;
import com.truelabelai.truelabel_ai.service.PersonalizationService;
import com.truelabelai.truelabel_ai.service.ProductComparisonService;
import com.truelabelai.truelabel_ai.service.ProductService;
import com.truelabelai.truelabel_ai.service.ScanHistoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
@Tag(name = "Products", description = "Endpoints for managing food products, uploading label images, looking up barcodes, and retrieving rule-based safety insights")
public class ProductController {

    private final ProductService productService;
    private final ScanHistoryService scanHistoryService;
    private final ProductComparisonService productComparisonService;
    private final PersonalizationService personalizationService;
    private final AlternativesService alternativesService;

    @Operation(
            summary = "Upload and process food label image(s)",
            description = "Uploads 1 to 5 food label photos ('image' or 'images'), performs multi-photo OCR and entity extraction using Gemini Vision, and creates or deduplicates the product in the catalog."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product already exists in catalog (deduplicated)",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ProductResponse.class))),
            @ApiResponse(responseCode = "201", description = "New product extracted and created successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ProductResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid image file (empty, unsupported format, or corrupt)",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "413", description = "File size exceeds the 10MB limit",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "422", description = "AI extraction failed validation (incomplete or invalid label data)",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "Gemini Vision AI upstream service error or timeout",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping(value = "/upload-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ProductResponse> uploadProductImage(
            @Parameter(
                    name = "image",
                    description = "Single food label image file (JPEG, PNG, WebP; max 10MB)",
                    schema = @Schema(type = "string", format = "binary")
            )
            @RequestParam(value = "image", required = false) MultipartFile image,
            @Parameter(
                    name = "images",
                    description = "Multiple food label image files (1 to 5 photos of front, ingredients, nutrition panel)"
            )
            @RequestParam(value = "images", required = false) List<MultipartFile> images) {
        List<MultipartFile> allImages = collectUploadedImages(image, images);
        UploadResult result = (allImages.size() == 1)
                ? productService.processProductImage(allImages.get(0))
                : productService.processProductImages(allImages);
        scanHistoryService.recordScan(result.product().getId(), InputType.IMAGE);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return new ResponseEntity<>(result.product(), status);
    }

    @Operation(
            summary = "Lookup product by barcode",
            description = "Queries Open Food Facts for the given barcode, extracts product metadata, ingredients, and composition, and stores or deduplicates the product in the catalog."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product already exists in catalog (deduplicated)",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ProductResponse.class))),
            @ApiResponse(responseCode = "201", description = "Product fetched from Open Food Facts and created successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ProductResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid barcode format or checksum validation failed",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Barcode not found in Open Food Facts database",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "Open Food Facts service failure or timeout",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/barcode/{code}")
    public ResponseEntity<ProductResponse> processBarcode(
            @Parameter(description = "Product barcode digits (UPC-A, EAN-8, EAN-13, ITF-14)", example = "737628064502")
            @PathVariable("code") String code) {
        UploadResult result = productService.processBarcode(code);
        scanHistoryService.recordScan(result.product().getId(), InputType.BARCODE);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return new ResponseEntity<>(result.product(), status);
    }

    @Operation(
            summary = "Complete product information with food label photo",
            description = "Validates the barcode and uploads a food label photo (field named 'image') to complete missing product information, avoiding duplicates with image catalog entries or merging missing fields into partial barcode entries."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product already complete, or partial product merged / barcode attached to matching product",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ProductResponse.class))),
            @ApiResponse(responseCode = "201", description = "New product created with image OCR and barcode assigned",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ProductResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid barcode format or invalid image file",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "413", description = "File size exceeds the 10MB limit",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "422", description = "AI extraction failed validation",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "Gemini Vision AI upstream service error or timeout",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping(value = "/barcode/{code}/label-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ProductResponse> processBarcodeLabelImage(
            @Parameter(description = "Product barcode digits (UPC-A, EAN-8, EAN-13, ITF-14)", example = "737628064502")
            @PathVariable("code") String code,
            @Parameter(
                    name = "image",
                    description = "Food label image file (JPEG, PNG, WebP; max 10MB)",
                    schema = @Schema(type = "string", format = "binary")
            )
            @RequestParam(value = "image", required = false) MultipartFile image,
            @Parameter(
                    name = "images",
                    description = "Multiple food label image files"
            )
            @RequestParam(value = "images", required = false) List<MultipartFile> images) {
        List<MultipartFile> allImages = collectUploadedImages(image, images);
        UploadResult result = (allImages.size() == 1)
                ? productService.processBarcodeLabelImage(code, allImages.get(0))
                : productService.processBarcodeLabelImages(code, allImages);
        scanHistoryService.recordScan(result.product().getId(), InputType.IMAGE);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return new ResponseEntity<>(result.product(), status);
    }

    @Operation(
            summary = "Supplement an existing product with label photo(s)",
            description = "Uploads 1 to 5 food label photos and merges extracted ingredients, claims, allergens, and nutrition facts into an existing product."
    )
    @PostMapping(value = "/{id}/label-images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ProductResponse> supplementProductLabelImages(
            @Parameter(description = "Unique database ID of the product", example = "1")
            @PathVariable("id") Long id,
            @RequestParam(value = "image", required = false) MultipartFile image,
            @RequestParam(value = "images", required = false) List<MultipartFile> images) {
        List<MultipartFile> allImages = collectUploadedImages(image, images);
        ProductResponse updated = productService.supplementProductWithImages(id, allImages);
        return ResponseEntity.ok(updated);
    }

    private List<MultipartFile> collectUploadedImages(MultipartFile image, List<MultipartFile> images) {
        List<MultipartFile> allImages = new ArrayList<>();
        if (image != null && !image.isEmpty()) {
            allImages.add(image);
        }
        if (images != null) {
            for (MultipartFile f : images) {
                if (f != null && !f.isEmpty()) {
                    allImages.add(f);
                }
            }
        }
        if (allImages.isEmpty()) {
            throw new InvalidImageException("Required image file is missing.");
        }
        return allImages;
    }

    @Operation(
            summary = "Create or deduplicate product from web page URL",
            description = "Fetches a food product e-commerce web page, extracts title, metadata, JSON-LD, and text content with SSRF protection, extracts product details using Gemini, and saves or deduplicates the product."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product already exists in catalog (deduplicated by URL or content hash)",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ProductResponse.class))),
            @ApiResponse(responseCode = "201", description = "New product created successfully from web page",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ProductResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid or unsafe URL (SSRF violation, disallowed IP range, or invalid format)",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "422", description = "Insufficient food label data found on the web page",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "Web page fetch failure, upstream server error, or timeout",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/url")
    public ResponseEntity<ProductResponse> processProductUrl(
            @Valid @RequestBody ProductUrlRequest request,
            @RequestParam(name = "refresh", defaultValue = "false") boolean refresh) {
        UploadResult result = refresh
                ? productService.processProductUrl(request.getUrl(), true)
                : productService.processProductUrl(request.getUrl());
        scanHistoryService.recordScan(result.product().getId(), InputType.URL);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return new ResponseEntity<>(result.product(), status);
    }

    @Operation(
            summary = "Get paginated list of products",
            description = "Retrieves a paginated list of summarized food products with optional filtering by name substring and input type."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Successfully retrieved page of products",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = PageResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid query or sort parameter",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping
    public ResponseEntity<PageResponse<ProductSummary>> getProducts(
            @Parameter(description = "Filter by product name substring (case-insensitive)", example = "granola")
            @RequestParam(name = "name", required = false) String name,
            @Parameter(description = "Filter by ingestion source (IMAGE, BARCODE, or URL)", example = "IMAGE")
            @RequestParam(name = "inputType", required = false) InputType inputType,
            @Parameter(description = "Page number (zero-based)", example = "0")
            @RequestParam(name = "page", defaultValue = "0") int page,
            @Parameter(description = "Page size", example = "20")
            @RequestParam(name = "size", defaultValue = "20") int size,
            @Parameter(description = "Sort specification in format 'property,asc|desc'. Supported: id, productName, createdAt", example = "createdAt,desc")
            @RequestParam(name = "sort", defaultValue = "createdAt,desc") String sort) {
        return ResponseEntity.ok(productService.getProducts(name, inputType, page, size, sort));
    }

    @Operation(
            summary = "Compare food products side-by-side",
            description = "Compares 2 to 4 food products side-by-side, evaluating per-100g normalized nutritional metrics, deterministic nutrition scores, allergen profiles, additives, and highlighting winner products per nutrient."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Comparison matrix computed successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ProductComparisonResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid product IDs (must provide 2 to 4 distinct IDs)",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "One or more product IDs not found in catalog",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/compare")
    public ResponseEntity<ProductComparisonResponse> compareProducts(
            @Parameter(description = "List of 2 to 4 distinct product IDs to compare", example = "1,2")
            @RequestParam(name = "ids", required = false) java.util.List<Long> ids) {
        return ResponseEntity.ok(productComparisonService.compareProducts(ids));
    }

    @Operation(
            summary = "Get product by ID",
            description = "Retrieves full details of a food product including ingredients, claims, and nutritional composition."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product retrieved successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ProductResponse.class))),
            @ApiResponse(responseCode = "404", description = "Product not found with specified ID",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/{id}")
    public ResponseEntity<ProductResponse> getProduct(
            @Parameter(description = "Unique database ID of the product", example = "1")
            @PathVariable Long id) {
        return ResponseEntity.ok(productService.getProductById(id));
    }

    @Operation(
            summary = "Get rule-based product insights",
            description = "Computes deterministic safety insights: allergen warnings, additive alerts with risk levels, hidden sugars detection, and dietary suitability tags."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Insights computed successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ProductInsights.class))),
            @ApiResponse(responseCode = "404", description = "Product not found with specified ID",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/{id}/insights")
    public ResponseEntity<ProductInsights> getProductInsights(
            @Parameter(description = "Unique database ID of the product", example = "1")
            @PathVariable Long id) {
        return ResponseEntity.ok(productService.getProductInsights(id));
    }

    @Operation(
            summary = "Get personalized product safety verdict",
            description = "Computes deterministic safety verdicts (SAFE, CAUTION, AVOID, UNKNOWN) for a product based on the authenticated user's dietary preferences, declared allergens, medical conditions, and custom nutrient thresholds."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Personalized insights computed successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = PersonalizedInsightsResponse.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized: missing or invalid authentication token",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Product not found with specified ID",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/{id}/personalized-insights")
    public ResponseEntity<PersonalizedInsightsResponse> getPersonalizedInsights(
            @Parameter(description = "Unique database ID of the product", example = "1")
            @PathVariable Long id) {
        return ResponseEntity.ok(personalizationService.getPersonalizedInsights(id));
    }

    @Operation(
            summary = "Suggest healthier product alternatives",
            description = "Suggests healthier food alternatives within the same category whose nutrition score beats the original product by at least 5 points, supplemented with transient Open Food Facts candidates if needed."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Healthier alternatives computed successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ProductAlternativesResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid limit parameter (must be between 1 and 10)",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized: missing or invalid authentication token",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Product not found with specified ID",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/{id}/alternatives")
    public ResponseEntity<ProductAlternativesResponse> getAlternatives(
            @Parameter(description = "Unique database ID of the product", example = "1")
            @PathVariable Long id,
            @Parameter(description = "Maximum number of suggestions to return (1-10, default 5)", example = "5")
            @RequestParam(name = "limit", defaultValue = "5") Integer limit) {
        return ResponseEntity.ok(alternativesService.getAlternatives(id, limit));
    }

    @Operation(
            summary = "Partially update product",
            description = "Updates editable fields of an existing product such as name, OCR text, ingredients, claims, or composition."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product updated successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ProductResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request payload or validation constraint failed",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Product not found with specified ID",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Update caused a conflict with another existing product",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProductResponse> updateProduct(
            @Parameter(description = "Unique database ID of the product", example = "1")
            @PathVariable Long id,
            @Valid @RequestBody ProductUpdateRequest request) {
        return ResponseEntity.ok(productService.updateProduct(id, request));
    }

    @Operation(
            summary = "Delete product",
            description = "Permanently deletes a food product and all related AI report records."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Product deleted successfully"),
            @ApiResponse(responseCode = "404", description = "Product not found with specified ID",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteProduct(
            @Parameter(description = "Unique database ID of the product", example = "1")
            @PathVariable Long id) {
        productService.deleteProduct(id);
        return ResponseEntity.noContent().build();
    }
}
