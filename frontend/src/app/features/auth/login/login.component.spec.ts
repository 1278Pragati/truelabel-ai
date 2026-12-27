import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { LoginComponent } from './login.component';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';

describe('LoginComponent', () => {
  let component: LoginComponent;
  let fixture: ComponentFixture<LoginComponent>;
  let router: Router;

  const mockAuthService = {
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

  it('should not render manual email/password inputs or register/forgot-password links', () => {
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('input[type="email"]')).toBeNull();
    expect(el.querySelector('input[type="password"]')).toBeNull();
    expect(el.querySelector('form')).toBeNull();
    expect(el.querySelector('a[href="/forgot-password"]')).toBeNull();
    expect(el.querySelector('a[href="/register"]')).toBeNull();
  });

  it('should render link to privacy notice and terms of use', () => {
    const link = (fixture.nativeElement as HTMLElement).querySelector('a[href="/privacy"]');
    expect(link).toBeTruthy();
    expect(link?.textContent).toContain('Privacy Notice');
  });

  it('should notify and navigate on Google authentication success', () => {
    component.generalError.set('previous error');
    component.onGoogleAuthenticated();

    expect(component.generalError()).toBeNull();
    expect(mockToastService.success).toHaveBeenCalledWith('Logged in with Google');
    expect(router.navigateByUrl).toHaveBeenCalledWith('/scan');
  });

  it('should display general error banner when set', () => {
    component.generalError.set('Google sign-in failed');
    fixture.detectChanges();

    const alert = (fixture.nativeElement as HTMLElement).querySelector('[role="alert"]');
    expect(alert?.textContent).toContain('Google sign-in failed');
  });
});
