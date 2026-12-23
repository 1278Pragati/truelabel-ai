package com.truelabelai.truelabel_ai.util;

import com.truelabelai.truelabel_ai.exception.ValidationFailedException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class BarcodeValidatorTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "73513537",        // GTIN-8
            "012345678905",    // GTIN-12
            "3017620422003",   // GTIN-13 (Nutella)
            "4006381333931",   // GTIN-13 (Stabilo Boss)
            "10012345678902"   // GTIN-14
    })
    @DisplayName("Valid GTIN-8/12/13/14 barcodes pass validation")
    void testValidBarcodes(String barcode) {
        assertTrue(BarcodeValidator.isValid(barcode));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "73513538",        // GTIN-8 wrong check digit
            "012345678901",    // GTIN-12 wrong check digit
            "3017620422000",   // GTIN-13 wrong check digit
            "10012345678900"   // GTIN-14 wrong check digit
    })
    @DisplayName("Barcodes with invalid checksum throw ValidationFailedException")
    void testInvalidChecksumThrows(String barcode) {
        assertThrows(ValidationFailedException.class, () -> BarcodeValidator.isValid(barcode));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "123",             // too short
            "1234567",         // 7 digits
            "123456789",       // 9 digits
            "12345678901",     // 11 digits
            "123456789012345"  // 15 digits
    })
    @DisplayName("Barcodes with invalid length throw ValidationFailedException")
    void testInvalidLengthThrows(String barcode) {
        assertThrows(ValidationFailedException.class, () -> BarcodeValidator.isValid(barcode));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "7351353A",
            "abcdefgh",
            "301762042200X"
    })
    @DisplayName("Non-numeric barcodes throw ValidationFailedException")
    void testNonNumericThrows(String barcode) {
        assertThrows(ValidationFailedException.class, () -> BarcodeValidator.isValid(barcode));
    }

    @Test
    @DisplayName("Null or blank barcodes throw ValidationFailedException")
    void testNullOrBlankThrows() {
        assertThrows(ValidationFailedException.class, () -> BarcodeValidator.isValid(null));
        assertThrows(ValidationFailedException.class, () -> BarcodeValidator.isValid(""));
        assertThrows(ValidationFailedException.class, () -> BarcodeValidator.isValid("   "));
    }
}
