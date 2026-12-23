import { describe, expect, it } from 'vitest';
import { isValidBarcode, validateBarcode } from './barcode-validator.util';

describe('BarcodeValidatorUtil', () => {
  describe('valid barcodes', () => {
    const validCases = [
      { code: '73513537', type: 'GTIN-8' },
      { code: '012345678905', type: 'GTIN-12' },
      { code: '3017620422003', type: 'GTIN-13 (Nutella)' },
      { code: '4006381333931', type: 'GTIN-13 (Stabilo Boss)' },
      { code: '10012345678902', type: 'GTIN-14' },
    ];

    it.each(validCases)('should validate valid $type: $code', ({ code }) => {
      const result = validateBarcode(code);
      expect(result.isValid).toBe(true);
      expect(result.normalizedCode).toBe(code);
      expect(result.error).toBeUndefined();
      expect(isValidBarcode(code)).toBe(true);
    });

    it('should trim surrounding whitespace from valid codes', () => {
      const result = validateBarcode('  3017620422003  ');
      expect(result.isValid).toBe(true);
      expect(result.normalizedCode).toBe('3017620422003');
    });
  });

  describe('invalid checksums', () => {
    const invalidChecksumCases = [
      { code: '73513538', type: 'GTIN-8' },
      { code: '012345678901', type: 'GTIN-12' },
      { code: '3017620422000', type: 'GTIN-13' },
      { code: '10012345678900', type: 'GTIN-14' },
    ];

    it.each(invalidChecksumCases)('should reject $type with wrong check digit: $code', ({ code }) => {
      const result = validateBarcode(code);
      expect(result.isValid).toBe(false);
      expect(result.error).toContain('checksum');
      expect(isValidBarcode(code)).toBe(false);
    });
  });

  describe('invalid length', () => {
    const invalidLengths = ['123', '1234567', '123456789', '12345678901', '123456789012345'];

    it.each(invalidLengths)('should reject barcode with invalid length: %s', (code) => {
      const result = validateBarcode(code);
      expect(result.isValid).toBe(false);
      expect(result.error).toContain('Invalid barcode length');
      expect(isValidBarcode(code)).toBe(false);
    });
  });

  describe('non-numeric characters', () => {
    const nonNumeric = ['7351353A', 'abcdefgh', '01234567890X', '301762042200X', '1001234567890X'];

    it.each(nonNumeric)('should reject non-numeric barcode: %s', (code) => {
      const result = validateBarcode(code);
      expect(result.isValid).toBe(false);
      expect(result.error).toContain('only digits');
      expect(isValidBarcode(code)).toBe(false);
    });
  });

  describe('null, empty, or blank barcodes', () => {
    it.each([null, undefined, '', '   ', '\t\n'])(
      'should reject blank/null/undefined input: %j',
      (val) => {
        const result = validateBarcode(val);
        expect(result.isValid).toBe(false);
        expect(result.error).toContain('must not be null or blank');
        expect(isValidBarcode(val)).toBe(false);
      },
    );
  });
});
