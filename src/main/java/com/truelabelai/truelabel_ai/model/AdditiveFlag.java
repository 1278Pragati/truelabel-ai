package com.truelabelai.truelabel_ai.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class AdditiveFlag {
    private String allergen;
    private String unlessContains;
    private Object nonVegan;
    private Object nonVegetarian;

    public boolean isNonVeganTrue() {
        return Boolean.TRUE.equals(nonVegan) || "true".equalsIgnoreCase(String.valueOf(nonVegan));
    }

    public boolean isNonVeganMaybe() {
        return "MAYBE".equalsIgnoreCase(String.valueOf(nonVegan));
    }

    public boolean isNonVegetarianTrue() {
        return Boolean.TRUE.equals(nonVegetarian) || "true".equalsIgnoreCase(String.valueOf(nonVegetarian));
    }

    public boolean isNonVegetarianMaybe() {
        return "MAYBE".equalsIgnoreCase(String.valueOf(nonVegetarian));
    }
}
