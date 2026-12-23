import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideZonelessChangeDetection,
} from '@angular/core';
import { TitleStrategy, provideRouter, withComponentInputBinding } from '@angular/router';
import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { routes } from './app.routes';
import { AppConfig, AppConfigService } from './core/config/app-config.service';
import { AuthService } from './core/services/auth.service';
import { authInterceptor } from './core/interceptors/auth.interceptor';
import { errorInterceptor } from './core/interceptors/error.interceptor';
import { AppTitleStrategy } from './core/services/app-title.strategy';

function initializeApplication(
  configService: AppConfigService,
  authService: AuthService,
): () => Promise<void> {
  return async () => {
    // Step 1: Load runtime config.json with fallback to default
    try {
      const response = await fetch('/config.json');
      if (response.ok) {
        const configJson = (await response.json()) as Partial<AppConfig>;
        configService.loadConfig(configJson);
      } else {
        configService.loadConfig(null);
      }
    } catch {
      configService.loadConfig(null);
    }

    // Step 2: Attempt silent session restore via HttpOnly refresh cookie before initial route resolution
    try {
      await firstValueFrom(authService.refreshSession());
    } catch {
      // Not logged in or refresh token expired/revoked - clear cleanly without blocking initial boot
      authService.clearSession();
    }
  };
}

export const appConfig: ApplicationConfig = {
  providers: [
    provideZonelessChangeDetection(),
    provideRouter(routes, withComponentInputBinding()),
    { provide: TitleStrategy, useClass: AppTitleStrategy },
    provideHttpClient(withFetch(), withInterceptors([authInterceptor, errorInterceptor])),
    provideAppInitializer(() => {
      const configService = inject(AppConfigService);
      const authService = inject(AuthService);
      return initializeApplication(configService, authService)();
    }),
  ],
};
