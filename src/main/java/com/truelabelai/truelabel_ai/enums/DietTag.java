package com.truelabelai.truelabel_ai.enums;

public enum DietTag {
    VEGAN,
    VEGETARIAN,
    KETO,
    GLUTEN_FREE,
    /**
     * Indicates whether the product has low added sugar (&le; 2g per serving and no added or disguised sugars).
     * <p>
     * Note: This tag is labelled "Low added sugar" in user-facing contexts and is not a medical endorsement
     * or clinical claim of suitability for individuals with diabetes.
     * </p>
     */
    DIABETIC_FRIENDLY,
    DAIRY_FREE
}
