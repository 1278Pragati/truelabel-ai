export interface BarcodeValidationResult {
  isValid: boolean;
  error?: string;
  normalizedCode?: string;
}

export function validateBarcode(barcode: string | null | undefined): BarcodeValidationResult {
  if (barcode === null || barcode === undefined || barcode.trim() === '') {
    return {
      isValid: false,
      error: 'Barcode must not be null or blank',
    };
  }

  const trimmed = barcode.trim();
  const len = trimmed.length;

  if (len !== 8 && len !== 12 && len !== 13 && len !== 14) {
    return {
      isValid: false,
      error: `Invalid barcode length: ${len}. Barcode must be GTIN-8, GTIN-12, GTIN-13, or GTIN-14`,
    };
  }

  for (let i = 0; i < len; i++) {
    const charCode = trimmed.charCodeAt(i);
    if (charCode < 48 || charCode > 57) {
      return {
        isValid: false,
        error: `Barcode must contain only digits: ${trimmed}`,
      };
    }
  }

  let sum = 0;
  let weight = 3;
  for (let i = len - 2; i >= 0; i--) {
    const digit = trimmed.charCodeAt(i) - 48;
    sum += digit * weight;
    weight = weight === 3 ? 1 : 3;
  }

  const expectedCheckDigit = (10 - (sum % 10)) % 10;
  const actualCheckDigit = trimmed.charCodeAt(len - 1) - 48;

  if (actualCheckDigit !== expectedCheckDigit) {
    return {
      isValid: false,
      error: `Invalid barcode checksum for '${trimmed}': expected ${expectedCheckDigit} but got ${actualCheckDigit}`,
    };
  }

  return {
    isValid: true,
    normalizedCode: trimmed,
  };
}

export function isValidBarcode(barcode: string | null | undefined): boolean {
  return validateBarcode(barcode).isValid;
}
