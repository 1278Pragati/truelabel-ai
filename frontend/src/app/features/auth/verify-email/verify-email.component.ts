import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthApiService } from '../../../api/auth-api.service';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';
import { ApiError } from '../../../core/models/api-error.model';
import { SpinnerComponent } from '../../../shared/components/spinner/spinner.component';

type VerificationStatus = 'MISSING_TOKEN' | 'VERIFYING' | 'VERIFIED' | 'ERROR';

@Component({
  selector: 'app-verify-email',
  standalone: true,
  imports: [RouterLink, SpinnerComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="flex min-h-screen items-center justify-center bg-gray-50 px-4 py-12">
      <div class="w-full max-w-md space-y-6 rounded-2xl bg-white p-8 shadow-sm ring-1 ring-gray-200 text-center">
        <div>
          <h1 class="text-2xl font-bold tracking-tight text-gray-900">Email Verification</h1>
          <p class="mt-1.5 text-sm text-gray-600">Confirming your TrueLabel AI email address</p>
        </div>

        @switch (status()) {
          @case ('VERIFYING') {
            <div class="py-6 flex flex-col items-center gap-3">
              <app-spinner size="lg" label="Verifying email address..." />
              <p class="text-sm font-medium text-gray-700">Verifying your email address...</p>
            </div>
          }

          @case ('VERIFIED') {
            <div role="status" class="rounded-xl bg-emerald-50 p-5 text-sm text-emerald-900 ring-1 ring-emerald-200 space-y-3">
              <p class="text-base font-bold">✓ Email verified</p>
              <p class="text-xs text-emerald-800 leading-relaxed">
                Your email address has been successfully verified.
              </p>
              <div class="pt-2">
                @if (isAuthenticated()) {
                  <a
                    routerLink="/scan"
                    class="inline-flex items-center justify-center rounded-lg bg-primary-600 px-4 py-2 text-xs font-semibold text-white hover:bg-primary-700"
                  >
                    Continue to TrueLabel AI
                  </a>
                } @else {
                  <a
                    routerLink="/login"
                    class="inline-flex items-center justify-center rounded-lg bg-primary-600 px-4 py-2 text-xs font-semibold text-white hover:bg-primary-700"
                  >
                    Sign in to your account
                  </a>
                }
              </div>
            </div>
          }

          @case ('MISSING_TOKEN') {
            <div role="alert" class="rounded-xl bg-amber-50 p-5 text-sm text-amber-900 ring-1 ring-amber-200 space-y-3">
              <p class="font-bold">Missing verification token</p>
              <p class="text-xs text-amber-800 leading-relaxed">
                No verification token was found in this link. Open the link from your verification email or request a new one from your profile settings.
              </p>
              <div class="pt-1 flex justify-center gap-3">
                @if (isAuthenticated()) {
                  <a routerLink="/profile" class="text-xs font-semibold text-amber-950 underline">
                    Go to Profile
                  </a>
                } @else {
                  <a routerLink="/login" class="text-xs font-semibold text-amber-950 underline">
                    Return to sign in
                  </a>
                }
              </div>
            </div>
          }

          @case ('ERROR') {
            <div role="alert" class="rounded-xl bg-red-50 p-5 text-sm text-red-900 ring-1 ring-red-200 space-y-3">
              <p class="font-bold">Verification failed</p>
              <p class="text-xs text-red-800 leading-relaxed">
                {{ errorMessage() || 'This verification link is invalid or has expired.' }}
              </p>
              <div class="pt-1 flex justify-center gap-3">
                <button
                  type="button"
                  (click)="retryVerification()"
                  class="rounded-lg bg-red-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-red-700"
                >
                  Try again
                </button>
                <a
                  [routerLink]="isAuthenticated() ? '/profile' : '/login'"
                  class="rounded-lg border border-red-300 bg-white px-3 py-1.5 text-xs font-semibold text-red-700 hover:bg-red-50"
                >
                  {{ isAuthenticated() ? 'Go to Profile' : 'Sign in' }}
                </a>
              </div>
            </div>
          }
        }
      </div>
    </main>
  `,
})
export class VerifyEmailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly authApi = inject(AuthApiService);
  private readonly authService = inject(AuthService);
  private readonly toast = inject(ToastService);

  readonly status = signal<VerificationStatus>('VERIFYING');
  readonly errorMessage = signal<string | null>(null);
  readonly isAuthenticated = this.authService.isAuthenticated;

  private token: string | null = null;

  ngOnInit(): void {
    const tokenParam = this.route.snapshot.queryParamMap.get('token')?.trim() || null;
    if (!tokenParam) {
      this.status.set('MISSING_TOKEN');
      return;
    }

    this.token = tokenParam;
    this.verify(tokenParam);
  }

  retryVerification(): void {
    if (!this.token) {
      this.status.set('MISSING_TOKEN');
      return;
    }
    this.verify(this.token);
  }

  private verify(token: string): void {
    this.status.set('VERIFYING');
    this.errorMessage.set(null);

    this.authApi.verifyEmail({ token }).subscribe({
      next: () => {
        this.status.set('VERIFIED');
        this.toast.success('Email verified successfully');
        if (this.authService.isAuthenticated()) {
          this.authService.loadCurrentUser().subscribe({ error: () => undefined });
        }
      },
      error: (err: unknown) => {
        this.status.set('ERROR');
        if (err instanceof ApiError) {
          this.errorMessage.set(err.friendlyMessage);
        } else {
          this.errorMessage.set('Invalid or expired verification token.');
        }
      },
    });
  }
}
