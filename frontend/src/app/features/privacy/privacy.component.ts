import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-privacy',
  standalone: true,
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="min-h-screen bg-gray-50 px-4 py-10 sm:px-6">
      <div class="mx-auto max-w-3xl space-y-6 rounded-2xl bg-white p-8 shadow-sm ring-1 ring-gray-200">
        <div class="flex flex-wrap items-center justify-between gap-3 border-b border-gray-100 pb-4">
          <div>
            <h1 class="text-2xl font-bold tracking-tight text-gray-900 sm:text-3xl">
              Privacy Notice & Terms of Use
            </h1>
            <p class="mt-1 text-xs text-gray-500">
              How TrueLabel AI handles account data, dietary profiles, and session cookies.
            </p>
          </div>
          <a
            [routerLink]="isAuthenticated() ? '/scan' : '/register'"
            class="text-xs font-semibold text-primary-600 hover:text-primary-700 underline"
          >
            {{ isAuthenticated() ? '← Back to App' : '← Back to Registration' }}
          </a>
        </div>

        <section class="space-y-2 text-sm text-gray-700 leading-relaxed">
          <h2 class="text-base font-bold text-gray-900">1. Informational & Non-Medical Disclaimer</h2>
          <p>
            TrueLabel AI provides automated food-label ingredient extraction, rule-based allergen/dietary checks, and AI-assisted evaluations for informational purposes only. Insights are not medical advice, diagnosis, or treatment. Always verify physical product packaging before consumption.
          </p>
        </section>

        <section class="space-y-2 text-sm text-gray-700 leading-relaxed">
          <h2 class="text-base font-bold text-gray-900">2. Data We Store</h2>
          <ul class="list-disc pl-5 space-y-1 text-xs sm:text-sm">
            <li><strong>Account Identity:</strong> Email address, optional display name, account role, verification status, and salted BCrypt password hash.</li>
            <li><strong>Health & Dietary Profile:</strong> Declared allergens, dietary preference, health conditions, and custom per-100g nutrient thresholds you explicitly save.</li>
            <li><strong>Scan History:</strong> Products you scan via barcode, label photo, or URL along with timestamps.</li>
          </ul>
        </section>

        <section class="space-y-2 text-sm text-gray-700 leading-relaxed">
          <h2 class="text-base font-bold text-gray-900">3. Strictly Necessary Cookies & Local Storage</h2>
          <p>
            TrueLabel AI uses a strictly necessary <code class="text-xs bg-gray-100 px-1 py-0.5 rounded">HttpOnly</code> refresh-token cookie scoped to <code class="text-xs bg-gray-100 px-1 py-0.5 rounded">/api/v1/auth</code> to keep your session signed in securely, and stores your light/dark theme preference in <code class="text-xs bg-gray-100 px-1 py-0.5 rounded">localStorage</code>. No third-party advertising or tracking cookies are used.
          </p>
        </section>

        <section class="space-y-2 text-sm text-gray-700 leading-relaxed">
          <h2 class="text-base font-bold text-gray-900">4. Your Data Rights</h2>
          <p>
            From your <a routerLink="/profile" class="text-primary-600 underline font-medium">Profile Settings</a>, you can update your dietary preferences, export a JSON copy of your personal data (<code class="text-xs bg-gray-100 px-1 py-0.5 rounded">Download my data</code>), delete individual or all scan history records, or permanently delete your account (<code class="text-xs bg-gray-100 px-1 py-0.5 rounded">Delete my account</code>).
          </p>
        </section>
      </div>
    </main>
  `,
})
export class PrivacyComponent {
  private readonly authService = inject(AuthService);
  readonly isAuthenticated = this.authService.isAuthenticated;
}
