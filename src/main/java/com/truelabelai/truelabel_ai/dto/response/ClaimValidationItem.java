package com.truelabelai.truelabel_ai.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClaimValidationItem {
    private String claim;
    private String verdict;
    private String reason;
}
