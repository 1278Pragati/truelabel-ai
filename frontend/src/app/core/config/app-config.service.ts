import { Injectable, signal } from '@angular/core';

export interface AppConfig {
  apiBaseUrl: string;
  googleClientId?: string;
  features?: {
    urlScan?: boolean;
  };
}

@Injectable({
  providedIn: 'root',
})
export class AppConfigService {
  private readonly configSignal = signal<AppConfig>({
    apiBaseUrl: 'http://localhost:8080',
    googleClientId: '',
    features: {
      urlScan: true,
    },
  });

  readonly config = this.configSignal.asReadonly();

  get apiBaseUrl(): string {
    return this.configSignal().apiBaseUrl;
  }

  get googleClientId(): string {
    return this.configSignal().googleClientId ?? '';
  }

  get isUrlScanEnabled(): boolean {
    return this.configSignal().features?.urlScan ?? true;
  }

  loadConfig(loaded: Partial<AppConfig> | null | undefined): void {
    const rawApiBaseUrl = loaded?.apiBaseUrl;
    const apiBaseUrl =
      typeof rawApiBaseUrl === 'string'
        ? rawApiBaseUrl.trim().replace(/\/+$/, '')
        : 'http://localhost:8080';
    const googleClientId =
      typeof loaded?.googleClientId === 'string' ? loaded.googleClientId.trim() : '';
    const features = {
      urlScan: loaded?.features?.urlScan ?? true,
    };
    this.configSignal.set({ apiBaseUrl, googleClientId, features });
  }
}
