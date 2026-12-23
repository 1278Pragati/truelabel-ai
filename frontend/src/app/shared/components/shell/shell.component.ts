import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { ThemeService } from '../../../core/services/theme.service';
import { ToastContainerComponent } from '../toast/toast-container.component';
import { OfflineBannerComponent } from '../offline-banner/offline-banner.component';

interface NavItem {
  label: string;
  route: string;
  icon: string;
  accentClass: string;
}

@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    ToastContainerComponent,
    OfflineBannerComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <!-- Skip to main content landmark for accessibility -->
    <a
      href="#main-content"
      class="sr-only focus:not-sr-only focus:fixed focus:top-4 focus:left-4 focus:z-50 focus:bg-[#FFE58A] focus:text-[#21162B] focus:px-4 focus:py-2 focus:font-bold focus:border-2 focus:border-[#21162B]"
    >
      Skip to main content
    </a>

    <!-- Offline Network Banner -->
    <app-offline-banner />

    <div class="min-h-screen flex flex-col text-[#21162B] dark:text-[#FFF5DC] transition-colors">
      <!-- Pop-Magazine Running Ticker Strip -->
      <div class="bg-[#21162B] text-[#FFE58A] border-b-2 border-[#21162B] overflow-hidden py-1.5 select-none" aria-hidden="true">
        <div class="zine-marquee-track font-mono-data text-[10px] font-medium uppercase tracking-[0.22em]">
          <span class="px-6">★ TRUElabel POP-MAGAZINE VOL.01</span>
          <span class="px-6 text-[#FF557C]">✦ DECODE EVERY INGREDIENT</span>
          <span class="px-6 text-[#54DCE0]">◆ SPOT HIDDEN SUGARS</span>
          <span class="px-6 text-[#FF873D]">● VERIFY PACKAGING CLAIMS</span>
          <span class="px-6 text-[#B9A5FF]">★ COMPARE FACE-TO-FACE</span>
          <span class="px-6">★ TRUElabel POP-MAGAZINE VOL.01</span>
          <span class="px-6 text-[#FF557C]">✦ DECODE EVERY INGREDIENT</span>
          <span class="px-6 text-[#54DCE0]">◆ SPOT HIDDEN SUGARS</span>
          <span class="px-6 text-[#FF873D]">● VERIFY PACKAGING CLAIMS</span>
          <span class="px-6 text-[#B9A5FF]">★ COMPARE FACE-TO-FACE</span>
        </div>
      </div>

      <!-- Desktop Magazine Masthead Navigation Bar -->
      <header class="hidden md:block bg-[#FFF5DC] dark:bg-[#191024] border-b-[3px] border-[#21162B] dark:border-[#FFE58A] sticky top-0 z-40">
        <div class="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
          <div class="flex h-[78px] items-center justify-between gap-6">
            <div class="flex items-center gap-8">
              <!-- Stacked Pop-Zine Wordmark -->
              <a
                routerLink="/scan"
                class="flex items-center gap-2.5 group focus-visible:outline focus-visible:outline-2"
              >
                <div class="bg-[#FF557C] text-[#21162B] manga-box-sm px-2.5 py-1 -rotate-2 group-hover:rotate-1 transition-transform">
                  <span class="font-display text-[32px] leading-none tracking-wide text-[#FFF5DC] drop-shadow-[2px_2px_0_#21162B]">
                    TRUE
                  </span>
                </div>
                <div class="flex flex-col leading-none">
                  <span class="font-editorial italic font-black text-[28px] tracking-tight text-[#21162B] dark:text-[#FFE58A]">
                    label
                  </span>
                  <span class="font-mono-data text-[9px] uppercase tracking-[0.2em] text-[#8528E8] dark:text-[#54DCE0] font-medium -mt-0.5">
                    ISSUE · 2026
                  </span>
                </div>
              </a>

              <!-- Bold Sticker Nav Tabs -->
              <nav aria-label="Main navigation" class="flex items-center gap-2">
                @for (item of navItems; track item.route) {
                  <a
                    [routerLink]="item.route"
                    [routerLinkActive]="item.accentClass + ' -translate-y-0.5 shadow-[4px_4px_0_#21162B] border-[#21162B] text-[#21162B] font-bold'"
                    [routerLinkActiveOptions]="{ exact: false }"
                    class="border-2 border-transparent px-4 py-1.5 font-masthead text-sm uppercase tracking-wider font-bold text-[#21162B] dark:text-[#FFF5DC] hover:border-[#21162B] dark:hover:border-[#FFE58A] hover:bg-[#FFE58A] hover:text-[#21162B] transition-all focus-visible:outline focus-visible:outline-2"
                  >
                    {{ item.label }}
                  </a>
                }
              </nav>
            </div>

            <!-- Right Editorial Controls -->
            <div class="flex items-center gap-3">
              <button
                type="button"
                (click)="themeService.toggleTheme()"
                [attr.aria-label]="'Current theme: ' + themeService.theme() + '. Click to change theme.'"
                class="manga-btn bg-[#FFE58A] text-[#21162B] px-3 py-1.5 text-sm font-bold"
                [title]="'Theme: ' + themeService.theme()"
              >
                <span aria-hidden="true">{{ themeIcon() }}</span>
              </button>

              <span class="hidden lg:inline-block font-mono-data text-[11px] bg-[#FFFDF5] dark:bg-[#261836] border-2 border-[#21162B] dark:border-[#B9A5FF] px-2.5 py-1 truncate max-w-[190px]">
                {{ userEmail() }}
              </span>

              <button
                type="button"
                (click)="onLogout()"
                class="manga-btn bg-[#21162B] dark:bg-[#FF557C] text-[#FFE58A] dark:text-[#21162B] px-4 py-1.5 font-mono-data text-[11px] font-bold uppercase tracking-[0.14em]"
              >
                Sign out
              </button>
            </div>
          </div>
        </div>
      </header>

      <!-- Mobile Top Masthead -->
      <header class="md:hidden bg-[#FFF5DC] dark:bg-[#191024] border-b-[3px] border-[#21162B] dark:border-[#FFE58A] sticky top-0 z-40 px-4 py-2.5 flex items-center justify-between">
        <a routerLink="/scan" class="flex items-center gap-1.5">
          <span class="bg-[#FF557C] border-2 border-[#21162B] px-2 py-0.5 font-display text-2xl leading-none text-[#FFF5DC] -rotate-2">
            TRUE
          </span>
          <span class="font-editorial italic font-black text-2xl text-[#21162B] dark:text-[#FFE58A]">
            label
          </span>
        </a>
        <div class="flex items-center gap-2">
          <button
            type="button"
            (click)="themeService.toggleTheme()"
            [attr.aria-label]="'Current theme: ' + themeService.theme() + '. Click to change theme.'"
            class="manga-box-sm bg-[#FFE58A] text-[#21162B] px-2 py-1 text-xs"
          >
            <span aria-hidden="true">{{ themeIcon() }}</span>
          </button>
          <button
            type="button"
            (click)="onLogout()"
            class="manga-box-sm bg-[#21162B] text-[#FFE58A] px-2.5 py-1 font-mono-data text-[10px] font-bold uppercase"
          >
            Exit
          </button>
        </div>
      </header>

      <!-- Main Content Area -->
      <main id="main-content" class="flex-1 pb-24 md:pb-12">
        <router-outlet />
      </main>

      <!-- Bold Editorial Footer Colophon -->
      <footer class="hidden md:block bg-[#21162B] text-[#FFF5DC] border-t-[3px] border-[#21162B] py-5">
        <div class="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8 flex items-center justify-between font-mono-data text-[11px] uppercase tracking-[0.16em]">
          <span class="flex items-center gap-2">
            <span class="inline-block px-2 py-0.5 bg-[#FF557C] text-[#21162B] font-bold">TRUElabel</span>
            <span>Food Science × Pop Editorial</span>
          </span>
          <span class="text-[#FFE58A]">Informational Only · Not Medical Advice</span>
          <span class="text-[#54DCE0]">Vol. 01 · 2026</span>
        </div>
      </footer>

      <!-- Mobile Bottom Dock -->
      <nav
        aria-label="Mobile navigation"
        class="md:hidden fixed bottom-0 left-0 right-0 z-40 bg-[#FFF5DC] dark:bg-[#191024] border-t-[3px] border-[#21162B] dark:border-[#FFE58A]"
      >
        <div class="grid grid-cols-4 h-16">
          @for (item of navItems; track item.route) {
            <a
              [routerLink]="item.route"
              routerLinkActive="bg-[#FFE58A] text-[#21162B] font-bold"
              [routerLinkActiveOptions]="{ exact: false }"
              class="inline-flex flex-col items-center justify-center font-mono-data text-[10px] uppercase tracking-wider text-[#21162B] dark:text-[#FFF5DC] border-r border-[#21162B]/20 last:border-r-0"
            >
              <span class="text-lg mb-0.5" aria-hidden="true">{{ item.icon }}</span>
              <span>{{ item.label }}</span>
            </a>
          }
        </div>
      </nav>

      <!-- Global Toast Container -->
      <app-toast-container />
    </div>
  `,
})
export class ShellComponent {
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  readonly themeService = inject(ThemeService);

  readonly navItems: NavItem[] = [
    { label: 'Scan', route: '/scan', icon: '📸', accentClass: 'bg-[#FFE58A]' },
    { label: 'History', route: '/history', icon: '📚', accentClass: 'bg-[#54DCE0]' },
    { label: 'Compare', route: '/compare', icon: '⚡', accentClass: 'bg-[#FF557C]' },
    { label: 'Profile', route: '/profile', icon: '🎟', accentClass: 'bg-[#B9A5FF]' },
  ];

  readonly themeIcon = computed(() => {
    const t = this.themeService.theme();
    if (t === 'dark') return '🌙';
    if (t === 'light') return '☀️';
    return '💻';
  });

  userEmail(): string {
    return this.authService.currentUser()?.email || '';
  }

  onLogout(): void {
    this.authService.logout().subscribe(() => {
      this.router.navigate(['/login']);
    });
  }
}
