export class ApiError extends Error {
  constructor(
    public readonly status: number,
    public readonly errorCode: string | null,
    public readonly friendlyMessage: string,
    public readonly rawMessage: string,
    public readonly fieldErrors?: Record<string, string>,
    public readonly suggestedAction?: string,
    public readonly retryAfterSeconds?: number,
  ) {
    super(friendlyMessage);
    this.name = 'ApiError';
  }
}

export const ERROR_CODE_MESSAGES: Record<string, string> = {
  RATE_LIMITED: 'Rate limit exceeded. Please wait a moment before trying again.',
  BARCODE_NOT_FOUND: 'Barcode not found in catalog. You can upload a label image to add it.',
  URL_NOT_ALLOWED: 'The provided URL is not allowed or failed security verification.',
  INSUFFICIENT_LABEL_DATA: 'Insufficient product information could be extracted from this label.',
  VALIDATION_ERROR: 'Validation failed. Please verify the form fields and submit again.',
  AUTHENTICATION_FAILED: 'Invalid email or password. Please try again.',
  ACCESS_DENIED: 'You do not have permission to perform this action.',
  INTERNAL_ERROR: 'An unexpected internal server error occurred.',
  EXTERNAL_SERVICE_ERROR: 'An external service is temporarily unavailable. Please try again shortly.',
  NETWORK_ERROR: 'Cannot reach the server. Please check your internet connection.',
};
