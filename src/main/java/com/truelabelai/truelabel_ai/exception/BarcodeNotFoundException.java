package com.truelabelai.truelabel_ai.exception;

import lombok.Getter;

@Getter
public class BarcodeNotFoundException extends ResourceNotFoundException {

    private final String errorCode = "BARCODE_NOT_FOUND";
    private final String suggestedAction = "UPLOAD_LABEL_IMAGE";

    public BarcodeNotFoundException(String message) {
        super(message);
    }
}
