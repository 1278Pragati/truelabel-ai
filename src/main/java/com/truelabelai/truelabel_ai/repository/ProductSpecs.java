package com.truelabelai.truelabel_ai.repository;

import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.InputType;
import org.springframework.data.jpa.domain.Specification;

public final class ProductSpecs {

    private ProductSpecs() {
    }

    public static String escapeLike(String input) {
        if (input == null) {
            return "";
        }
        return input
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    public static Specification<Product> hasNameContaining(String name) {
        return (root, query, cb) -> {
            if (name == null || name.trim().isBlank()) {
                return cb.conjunction();
            }
            String escaped = escapeLike(name.trim().toLowerCase());
            return cb.like(cb.lower(root.get("productName")), "%" + escaped + "%", '\\');
        };
    }

    public static Specification<Product> hasInputType(InputType inputType) {
        return (root, query, cb) -> {
            if (inputType == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("inputType"), inputType);
        };
    }

    public static Specification<Product> filterBy(String name, InputType inputType) {
        Specification<Product> spec = (root, query, cb) -> cb.conjunction();
        if (name != null && !name.trim().isBlank()) {
            spec = spec.and(hasNameContaining(name));
        }
        if (inputType != null) {
            spec = spec.and(hasInputType(inputType));
        }
        return spec;
    }
}
