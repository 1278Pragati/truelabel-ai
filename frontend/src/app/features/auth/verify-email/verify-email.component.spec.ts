import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { signal } from '@angular/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { VerifyEmailComponent } from './verify-email.component';
import { AuthApiService } from '../../../api/auth-api.service';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';
import { ApiError } from '../../../core/models/api-error.model';

describe('VerifyEmailComponent', () => {
  let authApiMock: { verifyEmail: ReturnType<typeof vi.fn> };
  let authServiceMock: {
    isAuthenticated: ReturnType<typeof signal<boolean>>;
    loadCurrentUser: ReturnType<typeof vi.fn>;
  };
  let toastMock: { success: ReturnType<typeof vi.fn> };

  function setup(token: string | null): ComponentFixture<VerifyEmailComponent> {
    TestBed.configureTestingModule({
      imports: [VerifyEmailComponent],
      providers: [
        provideRouter([]),
        { provide: AuthApiService, useValue: authApiMock },
        { provide: AuthService, useValue: authServiceMock },
        { provide: ToastService, useValue: toastMock },
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              queryParamMap: convertToParamMap(token ? { token } : {}),
            },
          },
        },
      ],
    });
    const fixture = TestBed.createComponent(VerifyEmailComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    authApiMock = {
      verifyEmail: vi.fn().mockReturnValue(of({ message: 'Email verified successfully.' })),
    };
    authServiceMock = {
      isAuthenticated: signal(false),
      loadCurrentUser: vi.fn().mockReturnValue(of({})),
    };
    toastMock = {
      success: vi.fn(),
    };
  });

  it('should display missing token state when token query param is absent', () => {
    const fixture = setup(null);
    expect(fixture.componentInstance.status()).toBe('MISSING_TOKEN');
    expect(authApiMock.verifyEmail).not.toHaveBeenCalled();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Missing verification token');
  });

  it('should verify email automatically when token is present and refresh user if authenticated', () => {
    authServiceMock.isAuthenticated.set(true);
    const fixture = setup('valid-token-123');

    expect(authApiMock.verifyEmail).toHaveBeenCalledWith({ token: 'valid-token-123' });
    expect(fixture.componentInstance.status()).toBe('VERIFIED');
    expect(toastMock.success).toHaveBeenCalledWith('Email verified successfully');
    expect(authServiceMock.loadCurrentUser).toHaveBeenCalled();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Email verified');
  });

  it('should display error state and allow retry when verification fails', () => {
    authApiMock.verifyEmail
      .mockReturnValueOnce(
        throwError(() => new ApiError(400, 'BAD_REQUEST', 'Invalid or expired verification token', 'Token expired')),
      )
      .mockReturnValueOnce(of({ message: 'Email verified successfully.' }));

    const fixture = setup('expired-token');
    expect(fixture.componentInstance.status()).toBe('ERROR');
    expect(fixture.componentInstance.errorMessage()).toBe('Invalid or expired verification token');

    fixture.componentInstance.retryVerification();
    fixture.detectChanges();

    expect(fixture.componentInstance.status()).toBe('VERIFIED');
    expect(authApiMock.verifyEmail).toHaveBeenCalledTimes(2);
  });
});
