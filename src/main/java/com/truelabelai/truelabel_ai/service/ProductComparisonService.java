package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.response.ProductComparisonResponse;

import java.util.List;

public interface ProductComparisonService {

    /**
     * Compares 2 to 4 distinct products side-by-side.
     *
     * @param ids list of product IDs to compare (must contain 2 to 4 distinct elements)
     * @return side-by-side comparison matrix with normalized nutrition, winner rankings, and scores
     */
    ProductComparisonResponse compareProducts(List<Long> ids);
}
