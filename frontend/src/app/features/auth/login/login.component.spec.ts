import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { LoginComponent } from './login.component';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';
import { ApiError } from '../../../core/models/api-error.model';

describe('LoginComponent', () => {
  let component: LoginComponent;
  let fixture: ComponentFixture<LoginComponent>;
  let router: Router;

  const mockAuthService = {
    login: vi.fn(),
    getAuthProviders: vi.fn(),
    loginWithGoogle: vi.fn(),
  };

  const mockToastService = {
    success: vi.fn(),
    error: vi.fn(),
  };

  beforeEach(async () => {
    vi.resetAllMocks();
    mockAuthService.getAuthProviders.mockReturnValue(
      of({ googleEnabled: false, googleClientId: null }),
    );

    await TestBed.configureTestingModule({
      imports: [LoginComponent],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: mockAuthService },
        { provide: ToastService, useValue: mockToastService },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(LoginComponent);
    component = fixture.componentInstance;
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigateByUrl');
    fixture.detectChanges();
  });

  it('should initialize with invalid empty form', () => {
    expect(component.form.valid).toBe(false);
    expect(component.form.controls.email.hasError('required')).toBe(true);
    expect(component.form.controls.password.hasError('required')).toBe(true);
  });

  it('should validate invalid email formats', () => {
    component.form.controls.email.setValue('invalid-email');
    expect(component.form.controls.email.hasError('email')).toBe(true);
    expect(component.form.valid).toBe(false);

    component.form.controls.email.setValue('valid@example.com');
    expect(component.form.controls.email.hasError('email')).toBe(false);
  });

  it('should toggle password visibility signal', () => {
    expect(component.showPassword()).toBe(false);
    component.togglePasswordVisibility();
    expect(component.showPassword()).toBe(true);
    component.togglePasswordVisibility();
    expect(component.showPassword()).toBe(false);
  });

  it('should not invoke authService.login if form is invalid', () => {
    component.onSubmit();
    expect(mockAuthService.login).not.toHaveBeenCalled();
    expect(component.form.controls.email.touched).toBe(true);
    expect(component.form.controls.password.touched).toBe(true);
  });

  it('should submit valid credentials, notify success, and navigate', () => {
    mockAuthService.login.mockReturnValue(
      of({
        accessToken: 'mock-access',
        refreshToken: 'mock-refresh',
        tokenType: 'Bearer',
        expiresIn: 900,
        user: { id: 1, email: 'test@example.com', displayName: 'Test', role: 'USER', createdAt: '', updatedAt: '' },
      }),
    );

    component.form.controls.email.setValue('test@example.com');
    component.form.controls.password.setValue('ValidPassword123');
    component.onSubmit();

    expect(mockAuthService.login).toHaveBeenCalledWith({
      email: 'test@example.com',
      password: 'ValidPassword123',
    });
    expect(mockToastService.success).toHaveBeenCalledWith('Logged in successfully');
    expect(router.navigateByUrl).toHaveBeenCalledWith('/scan');
  });

  it('should display inline field error when backend returns validation errors', () => {
    const errorResponse = new ApiError(
      400,
      'VALIDATION_ERROR',
      'Validation failed',
      'Bad Request',
      { email: 'Account does not exist' },
    );
    mockAuthService.login.mockReturnValue(throwError(() => errorResponse));

    component.form.controls.email.setValue('unknown@example.com');
    component.form.controls.password.setValue('SomePassword123');
    component.onSubmit();

    expect(component.generalError()).toBe('Validation failed');
    expect(component.form.controls.email.getError('serverError')).toBe('Account does not exist');
  });

  it('should render link to forgot password route', () => {
    const link = fixture.nativeElement.querySelector('a[routerLink="/forgot-password"]');
    expect(link).toBeTruthy();
    expect(link.textContent).toContain('Forgot password?');
  });

  it('should notify and navigate on Google authentication success', () => {
    component.generalError.set('previous error');
    component.onGoogleAuthenticated();

    expect(component.generalError()).toBeNull();
    expect(mockToastService.success).toHaveBeenCalledWith('Logged in with Google');
    expect(router.navigateByUrl).toHaveBeenCalledWith('/scan');
  });
});
