package com.truelabelai.truelabel_ai.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Exported user personal data including account info, profile, and scan history")
public class UserDataExportResponse {

    @Schema(description = "Account details")
    private UserResponse account;

    @Schema(description = "Health and dietary profile")
    private UserProfileResponse profile;

    @Schema(description = "Complete scan history")
    private List<ScanResponse> scans;
}
