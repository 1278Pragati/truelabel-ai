import { describe, expect, it } from 'vitest';
import { validateProductUrl } from './url-validator.util';

describe('UrlValidatorUtil', () => {
  it('should accept valid https URLs', () => {
    const result = validateProductUrl('https://example.com/products/cereal-123');
    expect(result.isValid).toBe(true);
    expect(result.error).toBeUndefined();
  });

  it('should accept valid http URLs', () => {
    const result = validateProductUrl('http://example.com/product');
    expect(result.isValid).toBe(true);
  });

  it('should reject URLs exceeding 2048 characters', () => {
    const longUrl = 'https://example.com/' + 'a'.repeat(2040);
    const result = validateProductUrl(longUrl);
    expect(result.isValid).toBe(false);
    expect(result.error).toContain('maximum length of 2048');
  });

  it('should reject URLs with embedded credentials', () => {
    const result = validateProductUrl('https://user:password@example.com/item');
    expect(result.isValid).toBe(false);
    expect(result.error).toContain('credentials');
  });

  it('should reject non-http/https protocols', () => {
    const ftp = validateProductUrl('ftp://example.com/file');
    expect(ftp.isValid).toBe(false);
    expect(ftp.error).toContain('http or https');

    const file = validateProductUrl('file:///etc/passwd');
    expect(file.isValid).toBe(false);

    const javascript = validateProductUrl('javascript:alert(1)');
    expect(javascript.isValid).toBe(false);
  });

  it('should reject malformed or blank strings', () => {
    expect(validateProductUrl('')?.isValid).toBe(false);
    expect(validateProductUrl('   ')?.isValid).toBe(false);
    expect(validateProductUrl(null)?.isValid).toBe(false);
    expect(validateProductUrl(undefined)?.isValid).toBe(false);
    expect(validateProductUrl('not-a-url')?.isValid).toBe(false);
  });
});
