package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.request.UserProfileRequest;
import com.truelabelai.truelabel_ai.dto.response.PersonalizedInsightsResponse;
import com.truelabelai.truelabel_ai.dto.response.UserProfileResponse;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.UserProfile;

public interface PersonalizationService {

    /**
     * Retrieves the profile of the current authenticated user, or default values if none exists.
     */
    UserProfileResponse getUserProfile();

    /**
     * Updates or creates the profile of the current authenticated user.
     * Validates allergen categories against allergens.json.
     */
    UserProfileResponse updateUserProfile(UserProfileRequest request);

    /**
     * Computes deterministic personalized safety verdicts and itemized violation reasons for a product.
     */
    PersonalizedInsightsResponse getPersonalizedInsights(Long productId);

    /**
     * Computes deterministic personalized safety verdicts and itemized violation reasons for an in-memory product
     * evaluated against a given UserProfile (or default profile if null).
     */
    PersonalizedInsightsResponse evaluateProduct(Product product, UserProfile profile);
}
