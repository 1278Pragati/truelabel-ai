import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from './auth.service';
import { AppConfigService } from '../config/app-config.service';
import { AuthResponse, LoginRequest, RegisterRequest } from '../models/user.model';

describe('AuthService', () => {
  let service: AuthService;
  let httpMock: HttpTestingController;
  let router: Router;

  const mockConfigService = {
    apiBaseUrl: 'http://localhost:8080',
    googleClientId: '',
    loadConfig: vi.fn(),
    config: vi.fn(),
  };

  const dummyAuthResponse: AuthResponse = {
    accessToken: 'sample-access-token',
    refreshToken: 'sample-refresh-token',
    tokenType: 'Bearer',
    expiresIn: 900,
    user: {
      id: 1,
      email: 'user@example.com',
      displayName: 'User',
      role: 'USER',
      createdAt: '2026-01-01',
      updatedAt: '2026-01-01',
    },
  };

  let store: Record<string, string> = {};
  const mockStorage = {
    getItem: (key: string) => store[key] ?? null,
    setItem: (key: string, value: string) => {
      store[key] = value;
    },
    removeItem: (key: string) => {
      delete store[key];
    },
    clear: () => {
      store = {};
    },
    length: 0,
    key: () => null,
  };

  beforeEach(() => {
    store = {};
    Object.defineProperty(window, 'localStorage', {
      value: mockStorage,
      writable: true,
      configurable: true,
    });
    Object.defineProperty(globalThis, 'localStorage', {
      value: mockStorage,
      writable: true,
      configurable: true,
    });
    localStorage.clear();
    vi.resetAllMocks();

    TestBed.configureTestingModule({
      providers: [
        AuthService,
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AppConfigService, useValue: mockConfigService },
      ],
    });

    service = TestBed.inject(AuthService);
    httpMock = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate');
  });

  it('login should send credentials, set signals, and NOT store refresh token in localStorage', () => {
    const payload: LoginRequest = { email: 'user@example.com', password: 'Password123' };

    service.login(payload).subscribe((res) => {
      expect(res).toEqual(dummyAuthResponse);
    });

    const req = httpMock.expectOne('http://localhost:8080/api/v1/auth/login');
    expect(req.request.method).toBe('POST');
    expect(req.request.withCredentials).toBe(true);
    expect(req.request.body).toEqual(payload);
    req.flush(dummyAuthResponse);

    expect(service.getAccessToken()).toBe('sample-access-token');
    expect(service.currentUser()?.email).toBe('user@example.com');
    expect(service.isAuthenticated()).toBe(true);
    expect(localStorage.getItem('truelabel_refresh_token')).toBeNull();
  });

  it('register should send credentials, set signals, and NOT store refresh token in localStorage', () => {
    const payload: RegisterRequest = { email: 'user@example.com', password: 'Password123', displayName: 'User' };

    service.register(payload).subscribe((res) => {
      expect(res).toEqual(dummyAuthResponse);
    });

    const req = httpMock.expectOne('http://localhost:8080/api/v1/auth/register');
    expect(req.request.method).toBe('POST');
    expect(req.request.withCredentials).toBe(true);
    req.flush(dummyAuthResponse);

    expect(service.getAccessToken()).toBe('sample-access-token');
    expect(localStorage.getItem('truelabel_refresh_token')).toBeNull();
  });

  it('refreshSession should post with withCredentials and X-Requested-With header without reading localStorage', () => {
    service.refreshSession().subscribe((res) => {
      expect(res).toEqual(dummyAuthResponse);
    });

    const req = httpMock.expectOne('http://localhost:8080/api/v1/auth/refresh');
    expect(req.request.method).toBe('POST');
    expect(req.request.withCredentials).toBe(true);
    expect(req.request.headers.get('X-Requested-With')).toBe('XMLHttpRequest');
    expect(req.request.body).toEqual({});
    req.flush(dummyAuthResponse);

    expect(service.getAccessToken()).toBe('sample-access-token');
    expect(localStorage.getItem('truelabel_refresh_token')).toBeNull();
  });

  it('refreshSession should clear session on failure', () => {
    let errorOccurred = false;
    service.refreshSession().subscribe({
      next: () => expect.unreachable(),
      error: () => {
        errorOccurred = true;
      },
    });

    const req = httpMock.expectOne('http://localhost:8080/api/v1/auth/refresh');
    req.flush({ message: 'Unauthorized' }, { status: 401, statusText: 'Unauthorized' });

    expect(errorOccurred).toBe(true);
    expect(service.getAccessToken()).toBeNull();
    expect(service.isAuthenticated()).toBe(false);
  });

  it('logout should call /auth/logout with credentials and X-Requested-With, clear session, and navigate to /login', () => {
    service.logout().subscribe();

    const req = httpMock.expectOne('http://localhost:8080/api/v1/auth/logout');
    expect(req.request.method).toBe('POST');
    expect(req.request.withCredentials).toBe(true);
    expect(req.request.headers.get('X-Requested-With')).toBe('XMLHttpRequest');
    req.flush({ message: 'Logged out successfully' });

    expect(service.getAccessToken()).toBeNull();
    expect(service.currentUser()).toBeNull();
    expect(router.navigate).toHaveBeenCalledWith(['/login']);
  });

  it('loginWithGoogle should post idToken with credentials and store session in memory', () => {
    service.loginWithGoogle('google-id-token').subscribe((res) => {
      expect(res).toEqual(dummyAuthResponse);
    });

    const req = httpMock.expectOne('http://localhost:8080/api/v1/auth/google');
    expect(req.request.method).toBe('POST');
    expect(req.request.withCredentials).toBe(true);
    expect(req.request.body).toEqual({ idToken: 'google-id-token' });
    req.flush(dummyAuthResponse);

    expect(service.getAccessToken()).toBe('sample-access-token');
    expect(service.isAuthenticated()).toBe(true);
  });

  it('getAuthProviders should fetch and cache provider settings', () => {
    let result: unknown;
    service.getAuthProviders().subscribe((res) => (result = res));

    const req = httpMock.expectOne('http://localhost:8080/api/v1/auth/providers');
    expect(req.request.method).toBe('GET');
    req.flush({ googleEnabled: true, googleClientId: 'cid-123.apps.googleusercontent.com' });

    expect(result).toEqual({
      googleEnabled: true,
      googleClientId: 'cid-123.apps.googleusercontent.com',
    });

    // Second call uses cached value
    service.getAuthProviders().subscribe((res) => (result = res));
    httpMock.expectNone('http://localhost:8080/api/v1/auth/providers');
    expect(result).toEqual({
      googleEnabled: true,
      googleClientId: 'cid-123.apps.googleusercontent.com',
    });
  });

  it('getAuthProviders should fall back cleanly on error', () => {
    mockConfigService.googleClientId = 'fallback-cid';
    let result: unknown;
    service.getAuthProviders().subscribe((res) => (result = res));

    const req = httpMock.expectOne('http://localhost:8080/api/v1/auth/providers');
    req.flush('error', { status: 500, statusText: 'Server Error' });

    expect(result).toEqual({
      googleEnabled: true,
      googleClientId: 'fallback-cid',
    });
    mockConfigService.googleClientId = '';
  });
});
