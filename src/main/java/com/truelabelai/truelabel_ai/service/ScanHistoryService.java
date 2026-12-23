package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.response.PageResponse;
import com.truelabelai.truelabel_ai.dto.response.ScanResponse;
import com.truelabelai.truelabel_ai.enums.InputType;

public interface ScanHistoryService {

    /**
     * Records a new scan entry for the currently authenticated user.
     *
     * @param productId ID of the scanned/returned product
     * @param source    Ingestion source (IMAGE or BARCODE)
     */
    void recordScan(Long productId, InputType source);

    /**
     * Retrieves paginated scan history for the currently authenticated user, ordered newest first.
     *
     * @param page zero-based page number
     * @param size page size (capped at 100)
     * @return paginated list of scans
     */
    PageResponse<ScanResponse> getCurrentUserScans(int page, int size);

    /**
     * Deletes a specific scan record belonging to the currently authenticated user.
     *
     * @param scanId ID of the scan record
     */
    void deleteScan(Long scanId);

    /**
     * Clears all scan history for the currently authenticated user.
     */
    void clearCurrentUserScans();

    /**
     * Deletes all scan records associated with a product (called on product deletion).
     *
     * @param productId ID of the deleted product
     */
    void deleteByProductId(Long productId);
}
