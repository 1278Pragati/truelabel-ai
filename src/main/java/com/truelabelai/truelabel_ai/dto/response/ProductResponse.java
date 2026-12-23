package com.truelabelai.truelabel_ai.dto.response;

import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductResponse {
    private Long id;
    private String productName;
    private InputType inputType;
    private String barcode;
    private String sourceUrl;
    private String rawOcrText;
    private List<Ingredient> ingredients;
    private List<Claim> claims;
    private Composition composition;
    private List<String> mayContain;
    private List<String> declaredAllergens;
    private String category;
    private String dataSource;
    private String attribution;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private DataCompleteness dataCompleteness;
}
