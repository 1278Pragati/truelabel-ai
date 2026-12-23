import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ForgotPasswordComponent } from './forgot-password.component';
import { AuthApiService } from '../../../api/auth-api.service';
import { ToastService } from '../../../core/services/toast.service';
import { ApiError } from '../../../core/models/api-error.model';

describe('ForgotPasswordComponent', () => {
  let component: ForgotPasswordComponent;
  let fixture: ComponentFixture<ForgotPasswordComponent>;

  const mockAuthApi = {
    forgotPassword: vi.fn(),
  };

  const mockToast = {
    success: vi.fn(),
    error: vi.fn(),
  };

  beforeEach(async () => {
    vi.resetAllMocks();

    await TestBed.configureTestingModule({
      imports: [ForgotPasswordComponent],
      providers: [
        provideRouter([]),
        { provide: AuthApiService, useValue: mockAuthApi },
        { provide: ToastService, useValue: mockToast },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ForgotPasswordComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should initialize with invalid empty form', () => {
    expect(component.form.valid).toBe(false);
    expect(component.form.controls.email.hasError('required')).toBe(true);
  });

  it('should validate email format', () => {
    component.form.controls.email.setValue('not-valid');
    expect(component.form.controls.email.hasError('email')).toBe(true);

    component.form.controls.email.setValue('user@example.com');
    expect(component.form.controls.email.valid).toBe(true);
  });

  it('should not call authApi if form is invalid', () => {
    component.onSubmit();
    expect(mockAuthApi.forgotPassword).not.toHaveBeenCalled();
    expect(component.form.controls.email.touched).toBe(true);
  });

  it('should dispatch request, set submitted state, and toast on success', () => {
    mockAuthApi.forgotPassword.mockReturnValue(of({ message: 'Instructions sent' }));

    component.form.controls.email.setValue('user@example.com');
    component.onSubmit();

    expect(mockAuthApi.forgotPassword).toHaveBeenCalledWith({ email: 'user@example.com' });
    expect(component.isSubmitted()).toBe(true);
    expect(mockToast.success).toHaveBeenCalledWith('Password reset instructions sent');
  });

  it('should display error message when request fails', () => {
    mockAuthApi.forgotPassword.mockReturnValue(
      throwError(() => new ApiError(500, 'SERVER_ERROR', 'Service temporarily unavailable', 'Service temporarily unavailable')),
    );

    component.form.controls.email.setValue('user@example.com');
    component.onSubmit();

    expect(component.isSubmitted()).toBe(false);
    expect(component.errorMessage()).toBe('Service temporarily unavailable');
  });
});
