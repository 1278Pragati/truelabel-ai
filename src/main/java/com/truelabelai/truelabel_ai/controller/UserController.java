package com.truelabelai.truelabel_ai.controller;

import com.truelabelai.truelabel_ai.dto.request.ChangePasswordRequest;
import com.truelabelai.truelabel_ai.dto.request.DeleteAccountRequest;
import com.truelabelai.truelabel_ai.dto.request.UserProfileRequest;
import com.truelabelai.truelabel_ai.dto.response.ErrorResponse;
import com.truelabelai.truelabel_ai.dto.response.PageResponse;
import com.truelabelai.truelabel_ai.dto.response.ScanResponse;
import com.truelabelai.truelabel_ai.dto.response.UserDataExportResponse;
import com.truelabelai.truelabel_ai.dto.response.UserProfileResponse;
import com.truelabelai.truelabel_ai.dto.response.UserResponse;
import com.truelabelai.truelabel_ai.service.PersonalizationService;
import com.truelabelai.truelabel_ai.service.ScanHistoryService;
import com.truelabelai.truelabel_ai.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@Tag(name = "Users", description = "Endpoints for managing user accounts, retrieving profile information, and managing scan history")
public class UserController {

    private final UserService userService;
    private final ScanHistoryService scanHistoryService;
    private final PersonalizationService personalizationService;

    @Operation(
            summary = "Get user health & dietary profile",
            description = "Retrieves the dietary preferences, declared allergens, medical conditions, and custom nutrient thresholds for the authenticated user. Returns default values if no profile has been saved yet."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User profile retrieved successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = UserProfileResponse.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized: missing or invalid authentication token",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/me/profile")
    public ResponseEntity<UserProfileResponse> getUserProfile() {
        return ResponseEntity.ok(personalizationService.getUserProfile());
    }

    @Operation(
            summary = "Update user health & dietary profile",
            description = "Updates or creates the dietary preferences, declared allergens, conditions, and custom maximum thresholds for the authenticated user. Validates allergen categories against allergens.json."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User profile updated successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = UserProfileResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request payload or unknown allergen category",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized: missing or invalid authentication token",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PutMapping("/me/profile")
    public ResponseEntity<UserProfileResponse> updateUserProfile(@Valid @RequestBody UserProfileRequest request) {
        return ResponseEntity.ok(personalizationService.updateUserProfile(request));
    }

    @Operation(
            summary = "Get current authenticated user profile",
            description = "Retrieves account information and role of the currently authenticated user based on the Bearer JWT token."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User profile retrieved successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = UserResponse.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized: missing or invalid authentication token",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Authenticated user not found",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/me")
    public ResponseEntity<UserResponse> getCurrentUser() {
        return ResponseEntity.ok(userService.getCurrentUserProfile());
    }

    @Operation(
            summary = "Delete user account",
            description = "Permanently deletes the authenticated user's account, profile, scans, refresh tokens, and anonymizes audit logs. Requires re-entering current password."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Account deleted successfully"),
            @ApiResponse(responseCode = "400", description = "Missing or malformed password confirmation",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized: missing token or incorrect password",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @DeleteMapping("/me")
    public ResponseEntity<Void> deleteCurrentUser(@Valid @RequestBody DeleteAccountRequest request) {
        userService.deleteCurrentUser(request.getPassword());
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Export user personal data",
            description = "Exports account details, health profile, and entire scan history for the authenticated user as JSON (password hash excluded)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Personal data exported successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = UserDataExportResponse.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized: missing or invalid authentication token",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/me/export")
    public ResponseEntity<UserDataExportResponse> exportCurrentUserData() {
        return ResponseEntity.ok(userService.exportCurrentUserData());
    }

    @Operation(
            summary = "Change user password",
            description = "Validates the current password, enforces password strength policy on new password, updates password, increments token version, and revokes all refresh tokens."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Password changed successfully"),
            @ApiResponse(responseCode = "400", description = "New password violates complexity policy",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized: missing token or incorrect current password",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/me/password")
    public ResponseEntity<Map<String, String>> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        userService.changeCurrentUserPassword(request.getCurrentPassword(), request.getNewPassword());
        return ResponseEntity.ok(Map.of("message", "Password changed successfully"));
    }

    @Operation(
            summary = "Get current user scan history",
            description = "Retrieves a paginated list of food products scanned by the authenticated user, ordered newest first. Page size is capped at 100."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Scan history retrieved successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = PageResponse.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized: missing or invalid authentication token",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/me/scans")
    public ResponseEntity<PageResponse<ScanResponse>> getCurrentUserScans(
            @Parameter(description = "Page number (zero-based)", example = "0")
            @RequestParam(name = "page", defaultValue = "0") int page,
            @Parameter(description = "Page size (capped at 100)", example = "20")
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok(scanHistoryService.getCurrentUserScans(page, size));
    }

    @Operation(
            summary = "Delete individual scan record",
            description = "Permanently deletes a specific scan record belonging to the authenticated user. Returns 404 if the scan does not exist or belongs to another user."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Scan deleted successfully"),
            @ApiResponse(responseCode = "401", description = "Unauthorized: missing or invalid authentication token",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Scan record not found or belongs to another user",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @DeleteMapping("/me/scans/{scanId}")
    public ResponseEntity<Void> deleteScan(
            @Parameter(description = "ID of the scan to delete", example = "1")
            @PathVariable("scanId") Long scanId) {
        scanHistoryService.deleteScan(scanId);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Clear all scan history",
            description = "Permanently deletes all scan records for the currently authenticated user."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Scan history cleared successfully"),
            @ApiResponse(responseCode = "401", description = "Unauthorized: missing or invalid authentication token",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    })
    @DeleteMapping("/me/scans")
    public ResponseEntity<Void> clearScanHistory() {
        scanHistoryService.clearCurrentUserScans();
        return ResponseEntity.noContent().build();
    }
}
