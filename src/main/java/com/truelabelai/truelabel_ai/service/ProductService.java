package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.request.ProductUpdateRequest;
import com.truelabelai.truelabel_ai.dto.response.PageResponse;
import com.truelabelai.truelabel_ai.dto.response.ProductInsights;
import com.truelabelai.truelabel_ai.dto.response.ProductResponse;
import com.truelabelai.truelabel_ai.dto.response.ProductSummary;
import com.truelabelai.truelabel_ai.dto.response.UploadResult;
import com.truelabelai.truelabel_ai.enums.InputType;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ProductService {
    UploadResult processProductImage(MultipartFile image);

    default UploadResult processProductImages(List<MultipartFile> images) {
        if (images == null || images.isEmpty()) {
            return processProductImage(null);
        }
        return processProductImage(images.get(0));
    }

    UploadResult processBarcode(String barcode);
    UploadResult processBarcodeLabelImage(String barcode, MultipartFile image);

    default UploadResult processBarcodeLabelImages(String barcode, List<MultipartFile> images) {
        if (images == null || images.isEmpty()) {
            return processBarcodeLabelImage(barcode, null);
        }
        return processBarcodeLabelImage(barcode, images.get(0));
    }

    default ProductResponse supplementProductWithImages(Long productId, List<MultipartFile> images) {
        throw new UnsupportedOperationException("Not implemented");
    }

    UploadResult processProductUrl(String url);

    default UploadResult processProductUrl(String url, boolean refresh) {
        return processProductUrl(url);
    }
    ProductResponse getProductById(Long id);
    PageResponse<ProductSummary> getProducts(String name, InputType inputType, int page, int size, String sort);
    void deleteProduct(Long id);
    ProductResponse updateProduct(Long id, ProductUpdateRequest request);
    ProductInsights getProductInsights(Long id);
}
