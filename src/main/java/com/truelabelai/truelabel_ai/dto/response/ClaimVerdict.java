package com.truelabelai.truelabel_ai.dto.response;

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
public class ClaimVerdict {
    private String claimText;
    private String verdict;
    private String reasoning;

    // Optional educational fields (v2 reports)
    private String whatItImplies;
    private String evidenceRequired;
    private String labelSupportStatus; // SUPPORTED, CONTRADICTED, INSUFFICIENT_DATA

    public ClaimVerdict(String claimText, String verdict, String reasoning) {
        this.claimText = claimText;
        this.verdict = verdict;
        this.reasoning = reasoning;
    }
}
