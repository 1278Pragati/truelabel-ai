package com.truelabelai.truelabel_ai.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdditiveInsight {
    private String code;
    private String name;
    private String concern; // LOW, MEDIUM, HIGH
    private String note;
    private String source;

    @Builder.Default
    private List<String> aliases = new ArrayList<>();
}
