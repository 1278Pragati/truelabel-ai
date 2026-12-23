import { Injectable, computed, signal } from '@angular/core';

export type ThemeMode = 'light' | 'dark' | 'system';

export const THEME_STORAGE_KEY = 'truelabel_theme';

@Injectable({
  providedIn: 'root',
})
export class ThemeService {
  private readonly themeSignal = signal<ThemeMode>('system');
  private readonly systemPrefersDarkSignal = signal<boolean>(false);

  readonly theme = this.themeSignal.asReadonly();

  readonly isDark = computed(() => {
    const current = this.themeSignal();
    if (current === 'dark') return true;
    if (current === 'light') return false;
    return this.systemPrefersDarkSignal();
  });

  constructor() {
    this.initializeTheme();
  }

  private initializeTheme(): void {
    if (typeof window === 'undefined') return;

    // 1. Detect system preference if matchMedia is available
    if (typeof window.matchMedia === 'function') {
      try {
        const mediaQuery = window.matchMedia('(prefers-color-scheme: dark)');
        this.systemPrefersDarkSignal.set(mediaQuery.matches);

        if (typeof mediaQuery.addEventListener === 'function') {
          mediaQuery.addEventListener('change', (e) => {
            this.systemPrefersDarkSignal.set(e.matches);
            this.applyThemeToDOM();
          });
        }
      } catch {
        // Fallback gracefully if matchMedia throws
      }
    }

    // 2. Read stored preference
    try {
      const stored = localStorage.getItem(THEME_STORAGE_KEY) as ThemeMode | null;
      if (stored === 'light' || stored === 'dark' || stored === 'system') {
        this.themeSignal.set(stored);
      }
    } catch {
      // Storage access blocked or restricted
    }

    this.applyThemeToDOM();
  }

  setTheme(mode: ThemeMode): void {
    this.themeSignal.set(mode);
    try {
      localStorage.setItem(THEME_STORAGE_KEY, mode);
    } catch {
      // Storage access blocked or restricted
    }
    this.applyThemeToDOM();
  }

  toggleTheme(): void {
    const current = this.themeSignal();
    if (current === 'system') {
      this.setTheme('dark');
    } else if (current === 'dark') {
      this.setTheme('light');
    } else {
      this.setTheme('system');
    }
  }

  private applyThemeToDOM(): void {
    if (typeof document === 'undefined') return;
    const isDarkMode = this.isDark();
    document.documentElement.classList.toggle('dark', isDarkMode);
  }
}
