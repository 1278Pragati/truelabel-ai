import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ResetPasswordComponent } from './reset-password.component';
import { AuthApiService } from '../../../api/auth-api.service';
import { ToastService } from '../../../core/services/toast.service';
import { ApiError } from '../../../core/models/api-error.model';

describe('ResetPasswordComponent', () => {
  let component: ResetPasswordComponent;
  let fixture: ComponentFixture<ResetPasswordComponent>;
  let router: Router;

  const mockAuthApi = {
    resetPassword: vi.fn(),
  };

  const mockToast = {
    success: vi.fn(),
    error: vi.fn(),
  };

  const mockActivatedRoute = {
    snapshot: {
      queryParamMap: {
        get: vi.fn((key: string) => (key === 'token' ? 'valid-test-token' : null)),
      },
    },
  };

  beforeEach(async () => {
    vi.resetAllMocks();

    await TestBed.configureTestingModule({
      imports: [ResetPasswordComponent],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: mockActivatedRoute },
        { provide: AuthApiService, useValue: mockAuthApi },
        { provide: ToastService, useValue: mockToast },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ResetPasswordComponent);
    component = fixture.componentInstance;
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate');
    fixture.detectChanges();
  });

  it('should read reset token from query params', () => {
    expect(component.token()).toBe('valid-test-token');
  });

  it('should validate password match and strength requirements', () => {
    component.form.controls.newPassword.setValue('short');
    component.form.controls.confirmPassword.setValue('short');
    expect(component.form.controls.newPassword.hasError('minlength')).toBe(true);

    component.form.controls.newPassword.setValue('onlylettersnodigit');
    component.form.controls.confirmPassword.setValue('onlylettersnodigit');
    expect(component.form.controls.newPassword.hasError('pattern')).toBe(true);

    component.form.controls.newPassword.setValue('ValidPass123!');
    component.form.controls.confirmPassword.setValue('DifferentPass123!');
    expect(component.form.hasError('passwordMismatch')).toBe(true);

    component.form.controls.confirmPassword.setValue('ValidPass123!');
    expect(component.form.valid).toBe(true);
  });

  it('should submit new password, toast, and navigate to /login', () => {
    mockAuthApi.resetPassword.mockReturnValue(of({ message: 'Success' }));

    component.form.controls.newPassword.setValue('ValidPass123!');
    component.form.controls.confirmPassword.setValue('ValidPass123!');
    component.onSubmit();

    expect(mockAuthApi.resetPassword).toHaveBeenCalledWith({
      token: 'valid-test-token',
      newPassword: 'ValidPass123!',
    });
    expect(mockToast.success).toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/login']);
  });

  it('should display error message on reset failure', () => {
    mockAuthApi.resetPassword.mockReturnValue(
      throwError(() => new ApiError(400, 'TOKEN_EXPIRED', 'Token has expired', 'Token has expired')),
    );

    component.form.controls.newPassword.setValue('ValidPass123!');
    component.form.controls.confirmPassword.setValue('ValidPass123!');
    component.onSubmit();

    expect(component.errorMessage()).toBe('Token has expired');
    expect(router.navigate).not.toHaveBeenCalled();
  });
});
