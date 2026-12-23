export interface UrlValidationResult {
  isValid: boolean;
  error?: string;
}

export function validateProductUrl(url: string | null | undefined): UrlValidationResult {
  if (!url || !url.trim()) {
    return { isValid: false, error: 'URL is required' };
  }

  const trimmed = url.trim();

  if (trimmed.length > 2048) {
    return { isValid: false, error: 'URL exceeds maximum length of 2048 characters' };
  }

  try {
    const parsed = new URL(trimmed);

    if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
      return { isValid: false, error: 'URL must use http or https protocol' };
    }

    if (parsed.username || parsed.password) {
      return { isValid: false, error: 'URLs with embedded credentials are not allowed' };
    }

    if (!parsed.hostname || parsed.hostname.length === 0) {
      return { isValid: false, error: 'URL must have a valid host' };
    }

    return { isValid: true };
  } catch {
    return { isValid: false, error: 'Please enter a valid web URL' };
  }
}
