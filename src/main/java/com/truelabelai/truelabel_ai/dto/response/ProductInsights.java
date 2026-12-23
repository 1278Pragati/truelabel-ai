package com.truelabelai.truelabel_ai.dto.response;

import com.truelabelai.truelabel_ai.enums.DietTag;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductInsights {

    @Builder.Default
    private List<String> allergens = new ArrayList<>();

    @Builder.Default
    private List<String> mayContainAllergens = new ArrayList<>();

    @Builder.Default
    private Map<String, TagResult> dietTags = new LinkedHashMap<>();

    @Builder.Default
    private List<AdditiveInsight> additives = new ArrayList<>();

    @Builder.Default
    private List<String> hiddenSugars = new ArrayList<>();

    @Builder.Default
    private List<String> addedSugarTerms = new ArrayList<>();

    public TagResult getTag(DietTag tag) {
        return dietTags.get(tag.name());
    }

    public TagResult getTag(String tag) {
        return dietTags.get(tag);
    }
}
