import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { authInterceptor, resetRefreshState } from './auth.interceptor';
import { AuthService } from '../services/auth.service';
import { AppConfigService } from '../config/app-config.service';
import { AuthResponse } from '../models/user.model';

describe('authInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;
  let router: Router;

  const mockAuthService = {
    getAccessToken: vi.fn(),
    refreshSession: vi.fn(),
    clearSession: vi.fn(),
  };

  const mockConfigService = {
    apiBaseUrl: 'http://localhost:8080',
    loadConfig: vi.fn(),
    config: vi.fn(),
  };

  beforeEach(() => {
    resetRefreshState();
    vi.resetAllMocks();
    mockAuthService.getAccessToken.mockReturnValue('valid-access-token');

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: mockAuthService },
        { provide: AppConfigService, useValue: mockConfigService },
      ],
    });

    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate');
  });

  it('should attach Bearer token and withCredentials to API requests', () => {
    http.get('http://localhost:8080/api/v1/users/me').subscribe();

    const req = httpMock.expectOne('http://localhost:8080/api/v1/users/me');
    expect(req.request.headers.get('Authorization')).toBe('Bearer valid-access-token');
    expect(req.request.withCredentials).toBe(true);
    req.flush({});
  });

  it('should NOT attach token to non-API URLs (external origins)', () => {
    http.get('https://external-service.com/api/data').subscribe();

    const req = httpMock.expectOne('https://external-service.com/api/data');
    expect(req.request.headers.has('Authorization')).toBe(false);
    expect(req.request.withCredentials).toBe(false);
    req.flush({});
  });

  it('should NOT attach token to login/register/refresh, but SHOULD attach Bearer token, withCredentials, and X-Requested-With on logout', () => {
    http.post('http://localhost:8080/api/v1/auth/login', {}).subscribe();
    const loginReq = httpMock.expectOne('http://localhost:8080/api/v1/auth/login');
    expect(loginReq.request.headers.has('Authorization')).toBe(false);
    expect(loginReq.request.withCredentials).toBe(true);
    loginReq.flush({});

    http.post('http://localhost:8080/api/v1/auth/google', {}).subscribe();
    const googleReq = httpMock.expectOne('http://localhost:8080/api/v1/auth/google');
    expect(googleReq.request.headers.has('Authorization')).toBe(false);
    expect(googleReq.request.withCredentials).toBe(true);
    googleReq.flush({});

    http.get('http://localhost:8080/api/v1/auth/providers').subscribe();
    const providersReq = httpMock.expectOne('http://localhost:8080/api/v1/auth/providers');
    expect(providersReq.request.headers.has('Authorization')).toBe(false);
    providersReq.flush({});

    http.post('http://localhost:8080/api/v1/auth/refresh', {}).subscribe();
    const refreshReq = httpMock.expectOne('http://localhost:8080/api/v1/auth/refresh');
    expect(refreshReq.request.headers.has('Authorization')).toBe(false);
    expect(refreshReq.request.withCredentials).toBe(true);
    expect(refreshReq.request.headers.get('X-Requested-With')).toBe('XMLHttpRequest');
    refreshReq.flush({});

    http.post('http://localhost:8080/api/v1/auth/logout', {}).subscribe();
    const logoutReq = httpMock.expectOne('http://localhost:8080/api/v1/auth/logout');
    expect(logoutReq.request.headers.get('Authorization')).toBe('Bearer valid-access-token');
    expect(logoutReq.request.withCredentials).toBe(true);
    expect(logoutReq.request.headers.get('X-Requested-With')).toBe('XMLHttpRequest');
    logoutReq.flush({});
  });

  it('should perform single-flight refresh across 3 concurrent 401s and retry once', () => {
    const newAuthResponse: AuthResponse = {
      accessToken: 'brand-new-access-token',
      refreshToken: 'new-refresh-token',
      tokenType: 'Bearer',
      expiresIn: 900,
      user: {
        id: 1,
        email: 'test@example.com',
        displayName: 'Test',
        role: 'USER',
        createdAt: '2026-01-01',
        updatedAt: '2026-01-01',
      },
    };

    mockAuthService.refreshSession.mockReturnValue(of(newAuthResponse));

    let res1Count = 0;
    let res2Count = 0;
    let res3Count = 0;

    // Trigger 3 concurrent requests to API
    http.get('http://localhost:8080/api/v1/products/1').subscribe(() => res1Count++);
    http.get('http://localhost:8080/api/v1/products/2').subscribe(() => res2Count++);
    http.get('http://localhost:8080/api/v1/products/3').subscribe(() => res3Count++);

    // Initial 3 requests fail with 401
    const req1 = httpMock.expectOne('http://localhost:8080/api/v1/products/1');
    const req2 = httpMock.expectOne('http://localhost:8080/api/v1/products/2');
    const req3 = httpMock.expectOne('http://localhost:8080/api/v1/products/3');

    req1.flush({ message: 'Unauthorized' }, { status: 401, statusText: 'Unauthorized' });
    req2.flush({ message: 'Unauthorized' }, { status: 401, statusText: 'Unauthorized' });
    req3.flush({ message: 'Unauthorized' }, { status: 401, statusText: 'Unauthorized' });

    // Verify exactly ONE call to refreshSession occurred
    expect(mockAuthService.refreshSession).toHaveBeenCalledTimes(1);

    // Retried requests must have the new token
    const retry1 = httpMock.expectOne('http://localhost:8080/api/v1/products/1');
    const retry2 = httpMock.expectOne('http://localhost:8080/api/v1/products/2');
    const retry3 = httpMock.expectOne('http://localhost:8080/api/v1/products/3');

    expect(retry1.request.headers.get('Authorization')).toBe('Bearer brand-new-access-token');
    expect(retry2.request.headers.get('Authorization')).toBe('Bearer brand-new-access-token');
    expect(retry3.request.headers.get('Authorization')).toBe('Bearer brand-new-access-token');

    retry1.flush({ id: 1, name: 'Product 1' });
    retry2.flush({ id: 2, name: 'Product 2' });
    retry3.flush({ id: 3, name: 'Product 3' });

    expect(res1Count).toBe(1);
    expect(res2Count).toBe(1);
    expect(res3Count).toBe(1);
  });

  it('should support same-origin empty apiBaseUrl without leaking tokens to external or non-api URLs', () => {
    mockConfigService.apiBaseUrl = '';

    http.get('/api/v1/users/me').subscribe();
    const apiReq = httpMock.expectOne('/api/v1/users/me');
    expect(apiReq.request.headers.get('Authorization')).toBe('Bearer valid-access-token');
    expect(apiReq.request.withCredentials).toBe(true);
    apiReq.flush({});

    http.get('/config.json').subscribe();
    const configReq = httpMock.expectOne('/config.json');
    expect(configReq.request.headers.has('Authorization')).toBe(false);
    expect(configReq.request.withCredentials).toBe(false);
    configReq.flush({});

    http.get('https://external-service.com/api/data').subscribe();
    const externalReq = httpMock.expectOne('https://external-service.com/api/data');
    expect(externalReq.request.headers.has('Authorization')).toBe(false);
    expect(externalReq.request.withCredentials).toBe(false);
    externalReq.flush({});

    mockConfigService.apiBaseUrl = 'http://localhost:8080';
  });

  it('should clear session and redirect to /login with returnUrl when refresh fails', () => {
    mockAuthService.refreshSession.mockReturnValue(throwError(() => new Error('Refresh token expired')));

    let errorReceived = false;
    http.get('http://localhost:8080/api/v1/products/1').subscribe({
      next: () => expect.unreachable('Should have failed'),
      error: () => {
        errorReceived = true;
      },
    });

    const req = httpMock.expectOne('http://localhost:8080/api/v1/products/1');
    req.flush({ message: 'Unauthorized' }, { status: 401, statusText: 'Unauthorized' });

    expect(errorReceived).toBe(true);
    expect(mockAuthService.clearSession).toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/login'], {
      queryParams: { returnUrl: '/' },
    });
  });
});
