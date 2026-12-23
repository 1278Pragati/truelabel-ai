import { TestBed } from '@angular/core/testing';
import { HttpClient, HttpHeaders, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { beforeEach, describe, expect, it } from 'vitest';
import { errorInterceptor } from './error.interceptor';
import { ApiError } from '../models/api-error.model';

describe('errorInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([errorInterceptor])),
        provideHttpClientTesting(),
      ],
    });

    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
  });

  it('should map RATE_LIMITED error and include Retry-After header info', () => {
    let capturedError: ApiError | null = null;

    http.get('/api/test').subscribe({
      next: () => expect.unreachable('Should have failed'),
      error: (err: ApiError) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne('/api/test');
    req.flush(
      {
        status: 429,
        errorCode: 'RATE_LIMITED',
        message: 'Rate limit exceeded',
      },
      {
        status: 429,
        statusText: 'Too Many Requests',
        headers: new HttpHeaders({ 'Retry-After': '30' }),
      },
    );

    expect(capturedError).not.toBeNull();
    expect(capturedError!.errorCode).toBe('RATE_LIMITED');
    expect(capturedError!.status).toBe(429);
    expect(capturedError!.retryAfterSeconds).toBe(30);
    expect(capturedError!.friendlyMessage).toContain('Retry in 30 seconds');
  });

  it('should map BARCODE_NOT_FOUND to friendly suggestion', () => {
    let capturedError: ApiError | null = null;

    http.get('/api/test').subscribe({
      next: () => expect.unreachable('Should have failed'),
      error: (err: ApiError) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne('/api/test');
    req.flush(
      {
        status: 404,
        errorCode: 'BARCODE_NOT_FOUND',
        suggestedAction: 'UPLOAD_LABEL_IMAGE',
      },
      { status: 404, statusText: 'Not Found' },
    );

    expect(capturedError).not.toBeNull();
    expect(capturedError!.errorCode).toBe('BARCODE_NOT_FOUND');
    expect(capturedError!.suggestedAction).toBe('UPLOAD_LABEL_IMAGE');
    expect(capturedError!.friendlyMessage).toContain('Barcode not found');
  });

  it('should map URL_NOT_ALLOWED errorCode', () => {
    let capturedError: ApiError | null = null;

    http.get('/api/test').subscribe({
      next: () => expect.unreachable('Should have failed'),
      error: (err: ApiError) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne('/api/test');
    req.flush(
      {
        status: 400,
        errorCode: 'URL_NOT_ALLOWED',
      },
      { status: 400, statusText: 'Bad Request' },
    );

    expect(capturedError!.errorCode).toBe('URL_NOT_ALLOWED');
    expect(capturedError!.friendlyMessage).toContain('URL is not allowed');
  });

  it('should map INSUFFICIENT_LABEL_DATA errorCode', () => {
    let capturedError: ApiError | null = null;

    http.get('/api/test').subscribe({
      next: () => expect.unreachable('Should have failed'),
      error: (err: ApiError) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne('/api/test');
    req.flush(
      {
        status: 422,
        errorCode: 'INSUFFICIENT_LABEL_DATA',
      },
      { status: 422, statusText: 'Unprocessable Entity' },
    );

    expect(capturedError!.errorCode).toBe('INSUFFICIENT_LABEL_DATA');
    expect(capturedError!.friendlyMessage).toContain('Insufficient product information');
  });

  it('should map 502 bad gateway to external service error message', () => {
    let capturedError: ApiError | null = null;

    http.get('/api/test').subscribe({
      next: () => expect.unreachable('Should have failed'),
      error: (err: ApiError) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne('/api/test');
    req.flush({ message: 'Bad Gateway' }, { status: 502, statusText: 'Bad Gateway' });

    expect(capturedError!.status).toBe(502);
    expect(capturedError!.friendlyMessage).toContain('external service is temporarily unavailable');
  });

  it('should sanitize 500 error and never leak raw backend exception text to user friendlyMessage', () => {
    let capturedError: ApiError | null = null;

    http.get('/api/test').subscribe({
      next: () => expect.unreachable('Should have failed'),
      error: (err: ApiError) => {
        capturedError = err;
      },
    });

    const rawBackendError = {
      timestamp: '2026-11-05T00:00:00',
      status: 500,
      error: 'Internal Server Error',
      message: 'NullPointerException at com.truelabelai.truelabel_ai.service.impl.InternalServiceImpl:142: Database connection pool exhausted',
      path: '/api/test',
    };

    const req = httpMock.expectOne('/api/test');
    req.flush(rawBackendError, { status: 500, statusText: 'Internal Server Error' });

    expect(capturedError!.status).toBe(500);
    expect(capturedError!.friendlyMessage).toBe('An unexpected internal server error occurred.');
    expect(capturedError!.friendlyMessage).not.toContain('NullPointerException');
    expect(capturedError!.friendlyMessage).not.toContain('Database connection pool');
  });

  it('should map status 0 to NETWORK_ERROR fallback', () => {
    let capturedError: ApiError | null = null;

    http.get('/api/test').subscribe({
      next: () => expect.unreachable('Should have failed'),
      error: (err: ApiError) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne('/api/test');
    req.error(new ProgressEvent('error'), { status: 0, statusText: 'Unknown Error' });

    expect(capturedError!.status).toBe(0);
    expect(capturedError!.errorCode).toBe('NETWORK_ERROR');
    expect(capturedError!.friendlyMessage).toContain('Cannot reach the server');
  });
});
