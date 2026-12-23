import { Injectable, computed, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { Observable, catchError, map, of, tap } from 'rxjs';
import { AppConfigService } from '../config/app-config.service';
import {
  AuthResponse,
  LoginRequest,
  RegisterRequest,
  Role,
  UserResponse,
} from '../models/user.model';

const REFRESH_TOKEN_STORAGE_KEY = 'truelabel_refresh_token';

@Injectable({
  providedIn: 'root',
})
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly configService = inject(AppConfigService);

  private readonly currentUserSignal = signal<UserResponse | null>(null);
  // Access token kept strictly in memory for security against persistence theft
  private readonly accessTokenSignal = signal<string | null>(null);

  readonly currentUser = this.currentUserSignal.asReadonly();
  readonly isAuthenticated = computed(() => this.currentUserSignal() !== null);
  readonly role = computed<Role | null>(() => this.currentUserSignal()?.role ?? null);

  private get authBaseUrl(): string {
    return `${this.configService.apiBaseUrl}/api/v1/auth`;
  }

  getAccessToken(): string | null {
    return this.accessTokenSignal();
  }

  getStoredRefreshToken(): string | null {
    return null;
  }

  register(payload: RegisterRequest): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${this.authBaseUrl}/register`, payload, { withCredentials: true })
      .pipe(tap((response) => this.handleAuthSuccess(response)));
  }

  login(payload: LoginRequest): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${this.authBaseUrl}/login`, payload, { withCredentials: true })
      .pipe(tap((response) => this.handleAuthSuccess(response)));
  }

  refreshSession(): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(
        `${this.authBaseUrl}/refresh`,
        {},
        {
          withCredentials: true,
          headers: {
            'X-Requested-With': 'XMLHttpRequest',
          },
        },
      )
      .pipe(
        tap((response) => {
          this.handleAuthSuccess(response);
        }),
        catchError((err) => {
          this.clearSession();
          throw err;
        }),
      );
  }

  loadCurrentUser(): Observable<UserResponse> {
    return this.http
      .get<UserResponse>(`${this.configService.apiBaseUrl}/api/v1/users/me`)
      .pipe(
        tap((user) => {
          this.currentUserSignal.set(user);
        }),
      );
  }

  logout(): Observable<void> {
    const clearAndRedirect = () => {
      this.clearSession();
      this.router.navigate(['/login']);
    };

    return this.http
      .post(
        `${this.authBaseUrl}/logout`,
        {},
        {
          withCredentials: true,
          headers: {
            'X-Requested-With': 'XMLHttpRequest',
          },
        },
      )
      .pipe(
        map(() => undefined),
        catchError(() => of(undefined)),
        tap(() => clearAndRedirect()),
      );
  }

  clearSession(): void {
    this.currentUserSignal.set(null);
    this.accessTokenSignal.set(null);
    try {
      localStorage.removeItem(REFRESH_TOKEN_STORAGE_KEY);
    } catch {
      // Storage access blocked or restricted
    }
  }

  private handleAuthSuccess(response: AuthResponse): void {
    this.accessTokenSignal.set(response.accessToken ?? null);
    this.currentUserSignal.set(response.user ?? null);

    // Refresh token is stored in an HttpOnly, Secure, SameSite=Strict cookie scoped to /api/v1/auth.
    // Not stored in localStorage to protect against XSS token exfiltration.
    try {
      localStorage.removeItem(REFRESH_TOKEN_STORAGE_KEY);
    } catch {
      // Ignore storage errors if localStorage is restricted
    }
  }
}
