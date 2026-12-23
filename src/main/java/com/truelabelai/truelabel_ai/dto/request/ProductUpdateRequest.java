package com.truelabelai.truelabel_ai.dto.request;

import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductUpdateRequest {

    @Size(min = 1, max = 255, message = "Product name must be between 1 and 255 characters")
    private String productName;

    private List<@Valid Ingredient> ingredients;

    private List<Claim> claims;

    private Composition composition;

    private List<String> mayContain;

    @Size(max = 255, message = "Category must not exceed 255 characters")
    private String category;
}
