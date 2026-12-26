import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { RegisterComponent } from './register.component';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';
import { ApiError } from '../../../core/models/api-error.model';

describe('RegisterComponent', () => {
  let component: RegisterComponent;
  let fixture: ComponentFixture<RegisterComponent>;
  let router: Router;

  const mockAuthService = {
    register: vi.fn(),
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
      imports: [RegisterComponent],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: mockAuthService },
        { provide: ToastService, useValue: mockToastService },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(RegisterComponent);
    component = fixture.componentInstance;
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate');
    fixture.detectChanges();
  });

  it('should initialize with invalid form', () => {
    expect(component.form.valid).toBe(false);
  });

  it('should enforce password complexity (min 8 chars, 1 letter, 1 digit)', () => {
    const passwordCtrl = component.form.controls.password;

    passwordCtrl.setValue('short1');
    expect(passwordCtrl.hasError('passwordPattern')).toBe(true);

    passwordCtrl.setValue('lettersonly');
    expect(passwordCtrl.hasError('passwordPattern')).toBe(true);

    passwordCtrl.setValue('12345678');
    expect(passwordCtrl.hasError('passwordPattern')).toBe(true);

    passwordCtrl.setValue('ValidPass1');
    expect(passwordCtrl.hasError('passwordPattern')).toBe(false);
  });

  it('should enforce displayName max length of 100 characters', () => {
    const nameCtrl = component.form.controls.displayName;
    nameCtrl.setValue('a'.repeat(101));
    expect(nameCtrl.hasError('maxlength')).toBe(true);

    nameCtrl.setValue('a'.repeat(100));
    expect(nameCtrl.hasError('maxlength')).toBe(false);
  });

  it('should register successfully and navigate to /scan', () => {
    mockAuthService.register.mockReturnValue(
      of({
        accessToken: 'access-token',
        refreshToken: 'refresh-token',
        tokenType: 'Bearer',
        expiresIn: 900,
        user: { id: 1, email: 'new@example.com', displayName: 'New User', role: 'USER', createdAt: '', updatedAt: '' },
      }),
    );

    component.form.controls.displayName.setValue('New User');
    component.form.controls.email.setValue('new@example.com');
    component.form.controls.password.setValue('ValidPass123');
    component.onSubmit();

    expect(mockAuthService.register).toHaveBeenCalledWith({
      email: 'new@example.com',
      password: 'ValidPass123',
      displayName: 'New User',
    });
    expect(mockToastService.success).toHaveBeenCalledWith('Registration successful!');
    expect(router.navigate).toHaveBeenCalledWith(['/scan']);
  });

  it('should show field-level errors when registration fails with 400', () => {
    const apiError = new ApiError(
      400,
      'VALIDATION_ERROR',
      'Validation error on registration fields',
      'Bad Request',
      { email: 'Email address already registered' },
    );
    mockAuthService.register.mockReturnValue(throwError(() => apiError));

    component.form.controls.email.setValue('existing@example.com');
    component.form.controls.password.setValue('ValidPass123');
    component.onSubmit();

    expect(component.generalError()).toBe('Validation error on registration fields');
    expect(component.form.controls.email.getError('serverError')).toBe('Email address already registered');
  });

  it('should render link to privacy notice and terms of use', () => {
    const link = (fixture.nativeElement as HTMLElement).querySelector('a[href="/privacy"]');
    expect(link).toBeTruthy();
    expect(link?.textContent).toContain('Privacy Notice');
  });

  it('should notify and navigate to /scan on Google authentication success', () => {
    component.onGoogleAuthenticated();
    expect(mockToastService.success).toHaveBeenCalledWith('Signed in with Google!');
    expect(router.navigate).toHaveBeenCalledWith(['/scan']);
  });
});
