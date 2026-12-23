import { TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  Router,
  RouterStateSnapshot,
  UrlTree,
  provideRouter,
} from '@angular/router';
import { signal } from '@angular/core';
import { beforeEach, describe, expect, it } from 'vitest';
import { authGuard } from './auth.guard';
import { guestGuard } from './guest.guard';
import { roleGuard } from './role.guard';
import { AuthService } from '../services/auth.service';
import { Role } from '../models/user.model';

describe('Guards', () => {
  let router: Router;
  const isAuthenticatedSignal = signal<boolean>(false);
  const roleSignal = signal<Role | null>(null);

  const mockAuthService = {
    isAuthenticated: isAuthenticatedSignal.asReadonly(),
    role: roleSignal.asReadonly(),
  };

  beforeEach(() => {
    isAuthenticatedSignal.set(false);
    roleSignal.set(null);

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: mockAuthService,
        },
      ],
    });

    router = TestBed.inject(Router);
  });

  describe('authGuard', () => {
    it('should allow navigation when authenticated', () => {
      isAuthenticatedSignal.set(true);

      const result = TestBed.runInInjectionContext(() =>
        authGuard({} as ActivatedRouteSnapshot, { url: '/scan' } as RouterStateSnapshot),
      );

      expect(result).toBe(true);
    });

    it('should redirect to /login?returnUrl= when not authenticated', () => {
      isAuthenticatedSignal.set(false);

      const result = TestBed.runInInjectionContext(() =>
        authGuard({} as ActivatedRouteSnapshot, { url: '/history' } as RouterStateSnapshot),
      );

      expect(result).toEqual(
        router.createUrlTree(['/login'], { queryParams: { returnUrl: '/history' } }),
      );
    });
  });

  describe('guestGuard', () => {
    it('should allow navigation when guest (not authenticated)', () => {
      isAuthenticatedSignal.set(false);

      const result = TestBed.runInInjectionContext(() =>
        guestGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
      );

      expect(result).toBe(true);
    });

    it('should redirect to /scan when authenticated user visits guest page', () => {
      isAuthenticatedSignal.set(true);

      const result = TestBed.runInInjectionContext(() =>
        guestGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
      );

      expect(result instanceof UrlTree).toBe(true);
      expect((result as UrlTree).toString()).toBe('/scan');
    });
  });

  describe('roleGuard', () => {
    it('should redirect to /login when not authenticated', () => {
      isAuthenticatedSignal.set(false);

      const guard = roleGuard('ADMIN');
      const result = TestBed.runInInjectionContext(() =>
        guard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
      );

      expect(result instanceof UrlTree).toBe(true);
      expect((result as UrlTree).toString()).toBe('/login');
    });

    it('should allow when user has matching role', () => {
      isAuthenticatedSignal.set(true);
      roleSignal.set('ADMIN');

      const guard = roleGuard('ADMIN');
      const result = TestBed.runInInjectionContext(() =>
        guard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
      );

      expect(result).toBe(true);
    });

    it('should redirect to /scan when user lacks role', () => {
      isAuthenticatedSignal.set(true);
      roleSignal.set('USER');

      const guard = roleGuard('ADMIN');
      const result = TestBed.runInInjectionContext(() =>
        guard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
      );

      expect(result instanceof UrlTree).toBe(true);
      expect((result as UrlTree).toString()).toBe('/scan');
    });
  });
});
