import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { GoogleSigninButtonComponent } from './google-signin-button.component';
import { AuthService } from '../../../core/services/auth.service';
import { GoogleIdentityService } from '../../../core/services/google-identity.service';
import { ThemeService } from '../../../core/services/theme.service';
import { ApiError } from '../../../core/models/api-error.model';

describe('GoogleSigninButtonComponent', () => {
  let component: GoogleSigninButtonComponent;
  let fixture: ComponentFixture<GoogleSigninButtonComponent>;

  const mockAuthService = {
    getAuthProviders: vi.fn(),
    loginWithGoogle: vi.fn(),
  };

  const mockGoogleIdentity = {
    loadScript: vi.fn(),
    initializeAndRender: vi.fn(),
  };

  const mockThemeService = {
    theme: vi.fn(() => 'light'),
  };

  beforeEach(async () => {
    vi.resetAllMocks();
    mockThemeService.theme.mockReturnValue('light');
    mockGoogleIdentity.loadScript.mockResolvedValue(undefined);

    await TestBed.configureTestingModule({
      imports: [GoogleSigninButtonComponent],
      providers: [
        { provide: AuthService, useValue: mockAuthService },
        { provide: GoogleIdentityService, useValue: mockGoogleIdentity },
        { provide: ThemeService, useValue: mockThemeService },
      ],
    }).compileComponents();
  });

  function createComponent() {
    fixture = TestBed.createComponent(GoogleSigninButtonComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  it('should show unavailable notice when Google OAuth is disabled', () => {
    mockAuthService.getAuthProviders.mockReturnValue(
      of({ googleEnabled: false, googleClientId: null }),
    );
    createComponent();

    expect(component.checking()).toBe(false);
    expect(component.enabled()).toBe(false);
    expect(fixture.nativeElement.querySelector('[data-testid="google-signin-container"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="google-signin-unavailable"]')).toBeTruthy();
    expect(mockGoogleIdentity.loadScript).not.toHaveBeenCalled();
  });

  it('should show unavailable notice when loading auth providers fails', () => {
    mockAuthService.getAuthProviders.mockReturnValue(throwError(() => new Error('network error')));
    createComponent();

    expect(component.checking()).toBe(false);
    expect(component.enabled()).toBe(false);
    expect(fixture.nativeElement.querySelector('[data-testid="google-signin-unavailable"]')).toBeTruthy();
  });

  it('should load GIS script, render button, and emit authenticated on valid credential', async () => {
    let capturedCallback: ((token: string) => void) | undefined;
    mockAuthService.getAuthProviders.mockReturnValue(
      of({ googleEnabled: true, googleClientId: 'test-client.apps.googleusercontent.com' }),
    );
    mockGoogleIdentity.initializeAndRender.mockImplementation(
      (_cid: string, _el: HTMLElement, cb: (token: string) => void) => {
        capturedCallback = cb;
      },
    );
    mockAuthService.loginWithGoogle.mockReturnValue(of({ accessToken: 'jwt' }));

    createComponent();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(component.enabled()).toBe(true);
    expect(mockGoogleIdentity.loadScript).toHaveBeenCalledTimes(1);
    expect(mockGoogleIdentity.initializeAndRender).toHaveBeenCalledTimes(1);

    const emitted = vi.fn();
    component.authenticated.subscribe(emitted);

    capturedCallback?.('google-id-token');
    expect(mockAuthService.loginWithGoogle).toHaveBeenCalledWith('google-id-token');
    expect(emitted).toHaveBeenCalledTimes(1);
  });

  it('should emit authError when backend rejects Google ID token', async () => {
    let capturedCallback: ((token: string) => void) | undefined;
    mockAuthService.getAuthProviders.mockReturnValue(
      of({ googleEnabled: true, googleClientId: 'test-client.apps.googleusercontent.com' }),
    );
    mockGoogleIdentity.initializeAndRender.mockImplementation(
      (_cid: string, _el: HTMLElement, cb: (token: string) => void) => {
        capturedCallback = cb;
      },
    );
    mockAuthService.loginWithGoogle.mockReturnValue(
      throwError(() => new ApiError(409, null, 'Unverified account exists', 'Conflict')),
    );

    createComponent();
    await fixture.whenStable();
    fixture.detectChanges();

    const errors: string[] = [];
    component.authError.subscribe((msg) => errors.push(msg));

    capturedCallback?.('bad-token');
    expect(errors).toEqual(['Unverified account exists']);
    expect(component.authenticating()).toBe(false);
  });

  it('should set loadFailed when Google script cannot load', async () => {
    mockAuthService.getAuthProviders.mockReturnValue(
      of({ googleEnabled: true, googleClientId: 'test-client.apps.googleusercontent.com' }),
    );
    mockGoogleIdentity.loadScript.mockRejectedValue(new Error('Network blocked'));

    createComponent();
    await Promise.resolve();
    await Promise.resolve();
    fixture.detectChanges();

    expect(component.loadFailed()).toBe(true);
    expect(fixture.nativeElement.textContent).not.toContain('email & password');
  });
});
