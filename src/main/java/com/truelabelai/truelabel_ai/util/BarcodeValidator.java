package com.truelabelai.truelabel_ai.util;

import com.truelabelai.truelabel_ai.exception.ValidationFailedException;

public final class BarcodeValidator {

    private BarcodeValidator() {
    }

    public static boolean isValid(String barcode) {
        if (barcode == null || barcode.isBlank()) {
            throw new ValidationFailedException("Barcode must not be null or blank");
        }

        String trimmed = barcode.trim();
        int len = trimmed.length();
        if (len != 8 && len != 12 && len != 13 && len != 14) {
            throw new ValidationFailedException(
                    "Invalid barcode length: " + len + ". Barcode must be GTIN-8, GTIN-12, GTIN-13, or GTIN-14"
            );
        }

        for (int i = 0; i < len; i++) {
            if (!Character.isDigit(trimmed.charAt(i))) {
                throw new ValidationFailedException("Barcode must contain only digits: " + trimmed);
            }
        }

        int sum = 0;
        int weight = 3;
        for (int i = len - 2; i >= 0; i--) {
            int digit = trimmed.charAt(i) - '0';
            sum += digit * weight;
            weight = (weight == 3) ? 1 : 3;
        }

        int expectedCheckDigit = (10 - (sum % 10)) % 10;
        int actualCheckDigit = trimmed.charAt(len - 1) - '0';

        if (actualCheckDigit != expectedCheckDigit) {
            throw new ValidationFailedException(
                    String.format("Invalid barcode checksum for '%s': expected %d but got %d",
                            trimmed, expectedCheckDigit, actualCheckDigit)
            );
        }

        return true;
    }

    public static void validate(String barcode) {
        isValid(barcode);
    }
}
