import { ComponentFixture, TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  Router,
  RouterStateSnapshot,
  provideRouter,
} from '@angular/router';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ProfileComponent } from './profile.component';
import { AuthApiService } from '../../api/auth-api.service';
import { UsersApiService } from '../../api/users-api.service';
import { AuthService } from '../../core/services/auth.service';
import { ToastService } from '../../core/services/toast.service';
import { UserProfileResponse, UserResponse } from '../../core/models/user.model';
import { ApiError } from '../../core/models/api-error.model';
import { pendingChangesGuard } from '../../core/guards/pending-changes.guard';

describe('ProfileComponent', () => {
  let component: ProfileComponent;
  let fixture: ComponentFixture<ProfileComponent>;
  let router: Router;

  let authApiMock: {
    resendVerification: ReturnType<typeof vi.fn>;
  };

  let usersApiMock: {
    getCurrentUser: ReturnType<typeof vi.fn>;
    getUserProfile: ReturnType<typeof vi.fn>;
    updateUserProfile: ReturnType<typeof vi.fn>;
    changePassword: ReturnType<typeof vi.fn>;
    exportUserData: ReturnType<typeof vi.fn>;
    deleteAccount: ReturnType<typeof vi.fn>;
  };

  let authServiceMock: {
    currentUser: ReturnType<typeof vi.fn>;
    logout: ReturnType<typeof vi.fn>;
    clearSession: ReturnType<typeof vi.fn>;
  };

  let toastMock: {
    success: ReturnType<typeof vi.fn>;
    error: ReturnType<typeof vi.fn>;
    info: ReturnType<typeof vi.fn>;
  };

  const dummyUser: UserResponse = {
    id: 1,
    email: 'user@example.com',
    displayName: 'Jane Doe',
    role: 'USER',
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
  };

  const dummyProfile: UserProfileResponse = {
    allergens: ['Peanuts', 'Gluten'],
    dietPreference: 'VEGAN',
    conditions: ['DIABETES'],
    maxSugarGPer100g: 10,
    maxSodiumMgPer100g: 400,
    maxSatFatGPer100g: 2.5,
    updatedAt: '2026-01-02T00:00:00Z',
  };

  beforeEach(async () => {
    authApiMock = {
      resendVerification: vi.fn().mockReturnValue(of({ message: 'Verification email sent.' })),
    };

    usersApiMock = {
      getCurrentUser: vi.fn().mockReturnValue(of(dummyUser)),
      getUserProfile: vi.fn().mockReturnValue(of(dummyProfile)),
      updateUserProfile: vi.fn().mockReturnValue(of(dummyProfile)),
      changePassword: vi.fn().mockReturnValue(of({ message: 'Password changed successfully' })),
      exportUserData: vi.fn().mockReturnValue(of({ account: dummyUser, profile: dummyProfile, scans: [] })),
      deleteAccount: vi.fn().mockReturnValue(of(undefined)),
    };

    authServiceMock = {
      currentUser: vi.fn().mockReturnValue(dummyUser),
      logout: vi.fn().mockReturnValue(of(undefined)),
      clearSession: vi.fn(),
    };

    toastMock = {
      success: vi.fn(),
      error: vi.fn(),
      info: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [ProfileComponent],
      providers: [
        provideRouter([]),
        { provide: AuthApiService, useValue: authApiMock },
        { provide: UsersApiService, useValue: usersApiMock },
        { provide: AuthService, useValue: authServiceMock },
        { provide: ToastService, useValue: toastMock },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ProfileComponent);
    component = fixture.componentInstance;
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate');
    fixture.detectChanges();
  });

  it('should load user details and profile on init and populate form', () => {
    expect(usersApiMock.getCurrentUser).toHaveBeenCalled();
    expect(usersApiMock.getUserProfile).toHaveBeenCalled();
    expect(component.profileForm.controls.allergens.value).toEqual(['Peanuts', 'Gluten']);
    expect(component.profileForm.controls.dietPreference.value).toBe('VEGAN');
    expect(component.profileForm.controls.conditions.value).toEqual(['DIABETES']);
    expect(component.profileForm.controls.maxSugarGPer100g.value).toBe(10);
    expect(component.profileForm.dirty).toBe(false);
  });

  it('should validate non-negative threshold values', () => {
    component.profileForm.controls.maxSugarGPer100g.setValue(-1);
    expect(component.profileForm.controls.maxSugarGPer100g.invalid).toBe(true);

    component.profileForm.controls.maxSugarGPer100g.setValue(0);
    expect(component.profileForm.controls.maxSugarGPer100g.valid).toBe(true);
  });

  it('should toggle allergens and mark form dirty', () => {
    expect(component.isAllergenSelected('Peanuts')).toBe(true);

    // Toggle off Peanuts
    component.toggleAllergen('Peanuts');
    expect(component.isAllergenSelected('Peanuts')).toBe(false);
    expect(component.profileForm.dirty).toBe(true);
    expect(component.hasPendingChanges()).toBe(true);

    // Toggle on Milk
    component.toggleAllergen('Milk');
    expect(component.isAllergenSelected('Milk')).toBe(true);
  });

  it('should toggle medical conditions', () => {
    expect(component.isConditionSelected('DIABETES')).toBe(true);
    expect(component.isConditionSelected('HYPERTENSION')).toBe(false);

    component.toggleCondition('HYPERTENSION');
    expect(component.isConditionSelected('HYPERTENSION')).toBe(true);
    expect(component.profileForm.dirty).toBe(true);
  });

  it('should save profile when valid and dirty, resetting pristine state', () => {
    const updatedProfile: UserProfileResponse = {
      ...dummyProfile,
      dietPreference: 'VEGETARIAN',
    };
    usersApiMock.updateUserProfile.mockReturnValue(of(updatedProfile));

    component.profileForm.controls.dietPreference.setValue('VEGETARIAN');
    component.profileForm.controls.dietPreference.markAsDirty();

    component.onSaveProfile();

    expect(usersApiMock.updateUserProfile).toHaveBeenCalledWith(
      expect.objectContaining({ dietPreference: 'VEGETARIAN' }),
    );
    expect(toastMock.success).toHaveBeenCalledWith(expect.stringContaining('successfully'));
    expect(component.profileForm.dirty).toBe(false);
    expect(component.hasPendingChanges()).toBe(false);
  });

  it('should map API field errors on save failure', () => {
    const err = new ApiError(
      400,
      'VALIDATION_FAILED',
      'Validation failed',
      'Invalid payload',
      { allergens: 'Unknown allergen: PeanutsX' },
    );
    usersApiMock.updateUserProfile.mockReturnValue(throwError(() => err));

    component.profileForm.controls.dietPreference.markAsDirty();
    component.onSaveProfile();

    expect(component.fieldErrors()['allergens']).toBe('Unknown allergen: PeanutsX');
    expect(component.serverError()).toBe('Validation failed');
  });

  it('should guard against unsaved changes with pendingChangesGuard', () => {
    const dummyRoute = {} as ActivatedRouteSnapshot;
    const dummyState = {} as RouterStateSnapshot;

    // Pristine: guard allows deactivation
    expect(pendingChangesGuard(component, dummyRoute, dummyState, dummyState)).toBe(true);

    // Dirty: guard triggers confirm dialog
    component.profileForm.markAsDirty();
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(false);

    const result = pendingChangesGuard(component, dummyRoute, dummyState, dummyState);
    expect(confirmSpy).toHaveBeenCalledWith(expect.stringContaining('unsaved changes'));
    expect(result).toBe(false);

    confirmSpy.mockRestore();
  });

  it('should support selecting extended diet preferences GLUTEN_FREE, DAIRY_FREE, and EGGETARIAN', () => {
    component.profileForm.controls.dietPreference.setValue('GLUTEN_FREE');
    expect(component.profileForm.controls.dietPreference.value).toBe('GLUTEN_FREE');

    component.profileForm.controls.dietPreference.setValue('DAIRY_FREE');
    expect(component.profileForm.controls.dietPreference.value).toBe('DAIRY_FREE');

    component.profileForm.controls.dietPreference.setValue('EGGETARIAN');
    expect(component.profileForm.controls.dietPreference.value).toBe('EGGETARIAN');
  });

  it('should logout user and navigate to /login', () => {
    component.onLogout();
    expect(authServiceMock.logout).toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/login']);
  });

  it('should change password and toast success when valid', () => {
    component.changePasswordForm.controls.currentPassword.setValue('OldPassword123!');
    component.changePasswordForm.controls.newPassword.setValue('NewPassword456!');

    component.onChangePassword();

    expect(usersApiMock.changePassword).toHaveBeenCalledWith({
      currentPassword: 'OldPassword123!',
      newPassword: 'NewPassword456!',
    });
    expect(toastMock.success).toHaveBeenCalledWith('Password changed successfully');
    expect(component.showPasswordForm()).toBe(false);
  });

  it('should export user data on download click', () => {
    // Stub URL methods
    const originalCreateObjectURL = window.URL.createObjectURL;
    const originalRevokeObjectURL = window.URL.revokeObjectURL;
    window.URL.createObjectURL = vi.fn().mockReturnValue('blob:mock-url');
    window.URL.revokeObjectURL = vi.fn();

    component.onDownloadData();

    expect(usersApiMock.exportUserData).toHaveBeenCalled();
    expect(toastMock.success).toHaveBeenCalledWith(expect.stringContaining('downloaded'));

    window.URL.createObjectURL = originalCreateObjectURL;
    window.URL.revokeObjectURL = originalRevokeObjectURL;
  });

  it('should open delete modal, validate password entry, and delete account', () => {
    component.openDeleteModal();
    expect(component.showDeleteModal()).toBe(true);

    component.deletePasswordControl.setValue('MySecretPassword123!');
    component.onConfirmDeleteAccount();

    expect(usersApiMock.deleteAccount).toHaveBeenCalledWith({
      password: 'MySecretPassword123!',
    });
    expect(authServiceMock.clearSession).toHaveBeenCalled();
    expect(toastMock.success).toHaveBeenCalledWith('Your account has been permanently deleted');
    expect(router.navigate).toHaveBeenCalledWith(['/login']);
    expect(component.showDeleteModal()).toBe(false);
  });

  it('should display unverified badge and resend verification email when emailVerified is false', () => {
    component.user.set({ ...dummyUser, emailVerified: false });
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('[data-testid="email-unverified-badge"]')).toBeTruthy();

    component.onResendVerification();
    expect(authApiMock.resendVerification).toHaveBeenCalled();
    expect(toastMock.success).toHaveBeenCalledWith('Verification email sent.');
  });

  it('should display verified badge when emailVerified is true', () => {
    component.user.set({ ...dummyUser, emailVerified: true });
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('[data-testid="email-verified-badge"]')).toBeTruthy();
    expect(compiled.querySelector('[data-testid="email-unverified-badge"]')).toBeNull();
  });
});
