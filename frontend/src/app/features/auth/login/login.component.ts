import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { ToastService } from '../../../core/services/toast.service';
import { MascotSnackComponent } from '../../../shared/components/zine/mascot-snack.component';
import { GoogleSigninButtonComponent } from '../../../shared/components/google-signin-button/google-signin-button.component';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [RouterLink, MascotSnackComponent, GoogleSigninButtonComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="min-h-screen flex items-center justify-center px-4 py-10">
      <div class="w-full max-w-4xl grid grid-cols-1 md:grid-cols-12 manga-box-lg overflow-hidden bg-[#FFFDF5] dark:bg-[#261836]">
        <!-- Left Saturated Electric Purple Magazine Cover Panel -->
        <div class="md:col-span-5 halftone-purple p-8 flex flex-col justify-between gap-6 border-b-[3px] md:border-b-0 md:border-r-[3px] border-[#21162B] text-[#FFF5DC] relative">
          <div class="flex items-center justify-between">
            <span class="bg-[#FFE58A] text-[#21162B] border-2 border-[#21162B] px-2.5 py-0.5 font-mono-data text-[10px] font-bold uppercase -rotate-2">
              VOL. 01
            </span>
            <span class="font-mono-data text-[10px] uppercase tracking-[0.2em] text-[#FFE58A]">
              2026 ED.
            </span>
          </div>

          <div class="space-y-2">
            <h1 class="font-display text-6xl sm:text-7xl leading-[0.84] text-[#FFF5DC] drop-shadow-[4px_4px_0_#21162B]">
              TRUE<span class="block font-editorial italic text-[#FFE58A] text-5xl sm:text-6xl">label</span>
            </h1>
            <p class="font-masthead text-sm font-medium text-[#FFF5DC]/90 leading-snug">
              Your colorful food-label detective magazine!
            </p>
          </div>

          <div class="flex items-end gap-3">
            <div class="w-24 h-24 shrink-0">
              <app-mascot-snack bgColor="#FF557C" />
            </div>
            <div class="speech-bubble px-3 py-2 text-[11px] font-bold leading-tight">
              Welcome, reader! ★
            </div>
          </div>
        </div>

        <!-- Right Cream OAuth Panel -->
        <div class="md:col-span-7 p-8 sm:p-10 flex flex-col justify-center space-y-6">
          <div>
            <span class="font-mono-data text-[10px] font-bold uppercase tracking-[0.18em] text-[#8528E8] dark:text-[#54DCE0]">
              READER LOGIN
            </span>
            <h2 class="font-display text-4xl text-[#21162B] dark:text-[#FFF5DC] tracking-wide mt-0.5">
              SIGN IN WITH GOOGLE
            </h2>
            <p class="mt-2 text-sm text-[#3F2B50] dark:text-[#E4D4F7] leading-relaxed">
              Continue with your Google account to scan, save, and compare food labels. New accounts are created automatically on your first sign-in.
            </p>
          </div>

          @if (generalError()) {
            <div role="alert" class="manga-box-sm bg-[#FF557C] text-[#21162B] p-3.5 text-xs font-bold">
              {{ generalError() }}
            </div>
          }

          <div class="pt-1">
            <app-google-signin-button
              buttonText="continue_with"
              (authenticated)="onGoogleAuthenticated()"
              (authError)="generalError.set($event)"
            />
          </div>

          <p class="text-center text-[11px] text-[#6C567C] dark:text-[#C9B7DE] leading-relaxed pt-4 border-t-2 border-dashed border-[#21162B]/20 dark:border-[#FFF5DC]/20">
            By continuing, you acknowledge our
            <a routerLink="/privacy" class="font-bold text-[#8528E8] dark:text-[#54DCE0] underline">
              Privacy Notice, Terms of Use, and strictly necessary cookie policy
            </a>.
          </p>
        </div>
      </div>
    </main>
  `,
})
export class LoginComponent {
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly toastService = inject(ToastService);

  readonly generalError = signal<string | null>(null);

  onGoogleAuthenticated(): void {
    this.generalError.set(null);
    this.toastService.success('Logged in with Google');
    const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl') || '/scan';
    this.router.navigateByUrl(returnUrl);
  }
}
