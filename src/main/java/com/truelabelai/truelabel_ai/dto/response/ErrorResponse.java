package com.truelabelai.truelabel_ai.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Standard API error response format")
public class ErrorResponse {

    @Schema(description = "Timestamp when the error occurred", example = "2026-10-25T19:50:00")
    private LocalDateTime timestamp;

    @Schema(description = "HTTP status code", example = "400")
    private int status;

    @Schema(description = "HTTP error reason phrase", example = "Bad Request")
    private String error;

    @Schema(description = "Detailed error message", example = "Product not found with id: 1")
    private String message;

    @Schema(description = "Map of field-level validation errors (if applicable)", example = "{\"barcode\": \"Invalid barcode format\"}")
    private Map<String, String> fieldErrors;

    @Schema(description = "Target URI path where the error occurred", example = "/api/v1/products/1")
    private String path;

    @Schema(description = "Application specific error code", example = "RATE_LIMITED")
    private String errorCode;

    @Schema(description = "Suggested follow-up action for the client", example = "UPLOAD_LABEL_IMAGE")
    private String suggestedAction;
}
