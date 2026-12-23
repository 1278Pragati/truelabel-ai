package com.truelabelai.truelabel_ai.dto.response;

import com.truelabelai.truelabel_ai.enums.InputType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "User scan history record")
public class ScanResponse {

    @Schema(description = "Unique ID of the scan record", example = "1")
    private Long scanId;

    @Schema(description = "ID of the scanned product", example = "42")
    private Long productId;

    @Schema(description = "Name of the scanned product", example = "Organic Almond Granola")
    private String productName;

    @Schema(description = "Barcode of the product (if available)", example = "737628064502")
    private String barcode;

    @Schema(description = "Input source through which the product was scanned (IMAGE or BARCODE)", example = "IMAGE")
    private InputType source;

    @Schema(description = "Timestamp when the scan occurred", example = "2026-10-26T09:15:00")
    private LocalDateTime scannedAt;
}
