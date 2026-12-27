import {
  HttpErrorResponse,
  HttpEvent,
  HttpHandlerFn,
  HttpInterceptorFn,
  HttpRequest,
} from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, filter, map, shareReplay, switchMap, take, throwError } from 'rxjs';
import { AppConfigService } from '../config/app-config.service';
import { AuthService } from '../services/auth.service';

// Module-level shared single-flight refresh observable across concurrent HTTP requests
let refreshObservable$: Observable<string> | null = null;

export function resetRefreshState(): void {
  refreshObservable$ = null;
}

function addAuthorizationHeader(req: HttpRequest<unknown>, token: string): HttpRequest<unknown> {
  return req.clone({
    setHeaders: {
      Authorization: `Bearer ${token}`,
    },
  });
}

export const authInterceptor: HttpInterceptorFn = (
  req: HttpRequest<unknown>,
  next: HttpHandlerFn,
): Observable<HttpEvent<unknown>> => {
  const authService = inject(AuthService);
  const configService = inject(AppConfigService);
  const router = inject(Router);

  const apiBaseUrl = configService.apiBaseUrl;
  const isApiRequest = apiBaseUrl ? req.url.startsWith(apiBaseUrl) : req.url.startsWith('/api/');

  const isAuthEndpoint =
    req.url.includes('/api/v1/auth/login') ||
    req.url.includes('/api/v1/auth/register') ||
    req.url.includes('/api/v1/auth/google') ||
    req.url.includes('/api/v1/auth/providers') ||
    req.url.includes('/api/v1/auth/refresh') ||
    req.url.includes('/api/v1/auth/forgot-password') ||
    req.url.includes('/api/v1/auth/reset-password') ||
    req.url.includes('/api/v1/auth/verify-email');

  // Do not attach token to non-API URLs (external origins)
  if (!isApiRequest) {
    return next(req);
  }

  const token = authService.getAccessToken();
  let outgoingRequest = req.clone({ withCredentials: true });

  if (req.url.includes('/api/v1/auth/refresh') || req.url.includes('/api/v1/auth/logout')) {
    outgoingRequest = outgoingRequest.clone({
      setHeaders: {
        'X-Requested-With': 'XMLHttpRequest',
      },
    });
  }

  if (token && !isAuthEndpoint) {
    outgoingRequest = addAuthorizationHeader(outgoingRequest, token);
  }

  return next(outgoingRequest).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401 && !isAuthEndpoint) {
        return handle401Unauthorized(req, next, authService, router);
      }
      return throwError(() => error);
    }),
  );
};

function handle401Unauthorized(
  req: HttpRequest<unknown>,
  next: HttpHandlerFn,
  authService: AuthService,
  router: Router,
): Observable<HttpEvent<unknown>> {
  if (!refreshObservable$) {
    refreshObservable$ = authService.refreshSession().pipe(
      map((authRes) => authRes.accessToken || ''),
      shareReplay(1),
      catchError((refreshErr: unknown) => {
        refreshObservable$ = null;
        const currentUrl = router.url || '/scan';
        authService.clearSession();
        router.navigate(['/login'], { queryParams: { returnUrl: currentUrl } });
        return throwError(() => refreshErr);
      }),
    );
  }

  return refreshObservable$.pipe(
    filter((newToken): newToken is string => Boolean(newToken)),
    take(1),
    switchMap((newToken) => {
      // Clear refresh observable after completion so future 401s can refresh again
      setTimeout(() => {
        refreshObservable$ = null;
      }, 0);
      return next(addAuthorizationHeader(req, newToken));
    }),
  );
}
