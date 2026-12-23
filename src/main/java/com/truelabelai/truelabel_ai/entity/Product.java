package com.truelabelai.truelabel_ai.entity;

import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.model.Claim;
import com.truelabelai.truelabel_ai.model.Composition;
import com.truelabelai.truelabel_ai.model.Ingredient;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "products")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_name")
    private String productName;

    @Enumerated(EnumType.STRING)
    @Column(name = "input_type", nullable = false)
    private InputType inputType;

    @Column(name = "barcode", length = 32)
    private String barcode;

    @Column(name = "source_url", columnDefinition = "TEXT")
    private String sourceUrl;

    @Column(name = "content_hash", length = 64)
    private String contentHash;

    @Column(name = "raw_ocr_text", columnDefinition = "TEXT")
    private String rawOcrText;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ingredients", columnDefinition = "jsonb")
    @Builder.Default
    private List<Ingredient> ingredients = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "claims", columnDefinition = "jsonb")
    @Builder.Default
    private List<Claim> claims = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "composition", columnDefinition = "jsonb")
    private Composition composition;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "may_contain", columnDefinition = "jsonb")
    @Builder.Default
    private List<String> mayContain = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "declared_allergens", columnDefinition = "jsonb")
    @Builder.Default
    private List<String> declaredAllergens = new ArrayList<>();

    @Column(name = "category", length = 255)
    private String category;

    @Column(name = "category_normalized", length = 255)
    private String categoryNormalized;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    public void updateCategoryNormalized() {
        if (this.category != null && !this.category.isBlank()) {
            this.categoryNormalized = com.truelabelai.truelabel_ai.util.CategoryNormalizer.normalize(this.category);
        } else {
            this.categoryNormalized = null;
        }
    }
}
