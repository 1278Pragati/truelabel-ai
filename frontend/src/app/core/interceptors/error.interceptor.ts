import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { catchError, throwError } from 'rxjs';
import { ApiError, ERROR_CODE_MESSAGES } from '../models/api-error.model';

interface BackendErrorPayload {
  message?: string;
  error?: string;
  errorCode?: string;
  status?: number;
  fieldErrors?: Record<string, string>;
  suggestedAction?: string;
}

function parseRetryAfter(headers: { get: (name: string) => string | null }): number | undefined {
  const retryHeader = headers.get('Retry-After');
  if (!retryHeader) return undefined;
  const parsed = parseInt(retryHeader, 10);
  return Number.isNaN(parsed) ? undefined : parsed;
}

export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  return next(req).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse)) {
        const networkError = new ApiError(
          0,
          'NETWORK_ERROR',
          ERROR_CODE_MESSAGES['NETWORK_ERROR'],
          'Network or client execution failure',
        );
        return throwError(() => networkError);
      }

      if (error.status === 0) {
        const netErr = new ApiError(
          0,
          'NETWORK_ERROR',
          ERROR_CODE_MESSAGES['NETWORK_ERROR'],
          error.message || 'Connection refused or offline',
        );
        return throwError(() => netErr);
      }

      const body = error.error as BackendErrorPayload | null;
      const errorCode = body?.errorCode || null;
      const rawMessage = body?.message || error.statusText || 'An error occurred';
      const retryAfter = parseRetryAfter(error.headers);

      let friendlyMessage: string;

      if (errorCode && ERROR_CODE_MESSAGES[errorCode]) {
        friendlyMessage = ERROR_CODE_MESSAGES[errorCode];
        if (errorCode === 'RATE_LIMITED' && retryAfter) {
          friendlyMessage += ` Retry in ${retryAfter} seconds.`;
        }
      } else if (error.status >= 500) {
        if (error.status === 502 || error.status === 503 || error.status === 504) {
          friendlyMessage = ERROR_CODE_MESSAGES['EXTERNAL_SERVICE_ERROR'];
        } else {
          friendlyMessage = ERROR_CODE_MESSAGES['INTERNAL_ERROR'] || 'An unexpected internal server error occurred.';
        }
      } else if (error.status === 400 && body?.fieldErrors && Object.keys(body.fieldErrors).length > 0) {
        friendlyMessage = ERROR_CODE_MESSAGES['VALIDATION_ERROR'];
      } else if (body?.message) {
        friendlyMessage = body.message;
      } else {
        friendlyMessage = 'Something went wrong. Please try again.';
      }

      const apiError = new ApiError(
        error.status,
        errorCode,
        friendlyMessage,
        rawMessage,
        body?.fieldErrors,
        body?.suggestedAction,
        retryAfter,
      );

      return throwError(() => apiError);
    }),
  );
};
