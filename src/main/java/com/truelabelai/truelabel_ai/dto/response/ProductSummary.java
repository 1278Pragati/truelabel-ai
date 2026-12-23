package com.truelabelai.truelabel_ai.dto.response;

import com.truelabelai.truelabel_ai.enums.InputType;

import java.time.LocalDateTime;

public record ProductSummary(
        Long id,
        String productName,
        InputType inputType,
        String barcode,
        LocalDateTime createdAt
) {
}
