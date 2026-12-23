package com.truelabelai.truelabel_ai.controller;

import com.truelabelai.truelabel_ai.dto.request.ProductChatRequest;
import com.truelabelai.truelabel_ai.dto.response.ErrorResponse;
import com.truelabelai.truelabel_ai.dto.response.ProductChatResponse;
import com.truelabelai.truelabel_ai.service.ProductChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
@Tag(name = "Product AI Chat", description = "Interactive Q&A assistant grounded in a product's label data")
public class ProductChatController {

    private final ProductChatService productChatService;

    @Operation(
            summary = "Ask AI about a product",
            description = "Answers a user's plain-language question about a specific product using its extracted ingredients, nutrition facts, claims, and rule-based insights."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Answer generated successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ProductChatResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid chat request",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Product not found",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/{productId}/chat")
    public ResponseEntity<ProductChatResponse> chatAboutProduct(
            @Parameter(description = "Unique database ID of the product", example = "1")
            @PathVariable Long productId,
            @Valid @RequestBody ProductChatRequest request) {
        return ResponseEntity.ok(productChatService.chat(productId, request));
    }
}
