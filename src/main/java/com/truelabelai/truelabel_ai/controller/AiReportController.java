package com.truelabelai.truelabel_ai.controller;

import com.truelabelai.truelabel_ai.dto.response.AiReportResponse;
import com.truelabelai.truelabel_ai.dto.response.ErrorResponse;
import com.truelabelai.truelabel_ai.service.AiReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
@Tag(name = "AI Reports", description = "Endpoints for generating and retrieving comprehensive AI health and transparency analysis reports")
public class AiReportController {

    private final AiReportService aiReportService;

    @Operation(
            summary = "Generate AI health report",
            description = "Generates an AI transparency report for a food product using Gemini AI, providing an overall health score (0-100), NOVA classification (1-4), claim verification verdicts, and health red flags. Returns cached report if already generated unless force=true."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cached report retrieved successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = AiReportResponse.class))),
            @ApiResponse(responseCode = "201", description = "New AI report generated successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = AiReportResponse.class))),
            @ApiResponse(responseCode = "404", description = "Product not found with specified ID",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "Gemini AI generation failed or external service error",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/{productId}/report")
    public ResponseEntity<AiReportResponse> generateReport(
            @Parameter(description = "Unique database ID of the product", example = "1")
            @PathVariable Long productId,
            @Parameter(description = "Force re-generation bypassing cache", example = "false")
            @RequestParam(name = "force", defaultValue = "false") boolean force) {
        AiReportResponse response = aiReportService.generate(productId, force);
        HttpStatus status = response.isCached() ? HttpStatus.OK : HttpStatus.CREATED;
        var responseBuilder = ResponseEntity.status(status);
        if (response.isRegenerationThrottled() || (force && response.isCached())) {
            responseBuilder.header("X-Report-Regeneration-Throttled", "true");
        }
        return responseBuilder.body(response);
    }

    @Operation(
            summary = "Get AI health report",
            description = "Retrieves previously generated AI health report for a product."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Report retrieved successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = AiReportResponse.class))),
            @ApiResponse(responseCode = "404", description = "Product or report not found",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/{productId}/report")
    public ResponseEntity<AiReportResponse> getReport(
            @Parameter(description = "Unique database ID of the product", example = "1")
            @PathVariable Long productId) {
        return ResponseEntity.ok(aiReportService.getReportByProductId(productId));
    }
}
