package com.truelabelai.truelabel_ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.truelabelai.truelabel_ai.entity.Product;

import java.util.Optional;

public interface BarcodeLookupService {
    Optional<Product> lookup(String barcode);
    Product mapToProduct(String barcode, JsonNode productNode);
}
