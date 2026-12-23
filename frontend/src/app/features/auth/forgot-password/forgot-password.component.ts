import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthApiService } from '../../../api/auth-api.service';
import { ToastService } from '../../../core/services/toast.service';
import { SpinnerComponent } from '../../../shared/components/spinner/spinner.component';
import { ApiError } from '../../../core/models/api-error.model';

interface ForgotPasswordForm {
  email: FormControl<string>;
}

@Component({
  selector: 'app-forgot-password',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, SpinnerComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="min-h-screen flex items-center justify-center px-4 py-12">
      <div class="w-full max-w-md manga-box-lg bg-[#FFFDF5] dark:bg-[#261836] overflow-hidden">
        <div class="halftone-orange border-b-[3px] border-[#21162B] px-8 py-6 text-[#21162B]">
          <span class="bg-[#FFE58A] border-2 border-[#21162B] px-2.5 py-0.5 font-mono-data text-[10px] font-bold uppercase -rotate-1 inline-block">
            ACCOUNT RECOVERY
          </span>
          <h1 class="font-display text-5xl leading-none mt-2">RESET PASSWORD</h1>
          <p class="font-masthead text-xs font-bold mt-1">
            We'll send a fresh reset link valid for 30 minutes.
          </p>
        </div>

        <div class="p-8 space-y-6">
          @if (isSubmitted()) {
            <div role="status" class="manga-box bg-[#54DCE0] text-[#21162B] p-5 space-y-3">
              <p class="font-display text-3xl leading-none">REQUEST RECEIVED ★</p>
              <p class="font-masthead text-xs font-bold leading-relaxed">
                If an account with that email exists, we've sent instructions to reset your password. The link is valid for 30 minutes.
              </p>
              <div class="pt-1">
                <a
                  routerLink="/login"
                  class="inline-flex items-center manga-box-sm bg-[#FFF5DC] px-3 py-1.5 font-mono-data text-[11px] font-bold uppercase text-[#21162B]"
                >
                  ← Return to sign in
                </a>
              </div>
            </div>
          } @else {
            @if (errorMessage()) {
              <div role="alert" class="manga-box-sm bg-[#FF557C] text-[#21162B] p-3.5 text-xs font-bold">
                {{ errorMessage() }}
              </div>
            }

            <form [formGroup]="form" (ngSubmit)="onSubmit()" class="space-y-5" novalidate>
              <div>
                <label for="email" class="block font-mono-data text-[10px] font-bold uppercase tracking-[0.14em] text-[#21162B] dark:text-[#FFE58A]">Email address</label>
                <div class="mt-1.5">
                  <input
                    id="email"
                    type="email"
                    formControlName="email"
                    autocomplete="email"
                    class="block w-full border-[2.5px] border-[#21162B] dark:border-[#B9A5FF] bg-[#FFF5DC] dark:bg-[#191024] px-3.5 py-2.5 text-[#21162B] dark:text-[#FFF5DC] focus:outline-hidden focus:ring-2 focus:ring-[#8528E8] text-sm font-medium"
                    [class.border-[#FF557C]]="isFieldInvalid('email')"
                    placeholder="name@example.com"
                  />
                </div>
                @if (isFieldInvalid('email')) {
                  <p class="mt-1 text-xs font-bold text-[#FF557C]" role="alert">
                    {{ getEmailErrorMessage() }}
                  </p>
                }
              </div>

              <button
                type="submit"
                [disabled]="isSubmitting()"
                class="w-full manga-btn bg-[#FFE58A] hover:bg-[#FF873D] text-[#21162B] py-3 font-display text-2xl tracking-wider uppercase flex justify-center items-center gap-2 disabled:opacity-50"
              >
                @if (isSubmitting()) {
                  <app-spinner size="sm" label="Sending link..." />
                  <span>SENDING LINK...</span>
                } @else {
                  <span>SEND RESET LINK →</span>
                }
              </button>
            </form>

            <p class="text-center text-sm text-[#3F2B50] dark:text-[#E4D4F7] pt-3 border-t-2 border-dashed border-[#21162B]/20 dark:border-[#FFF5DC]/20">
              Remember your password?
              <a routerLink="/login" class="font-bold text-[#8528E8] dark:text-[#FFE58A] underline">Sign in</a>
            </p>
          }
        </div>
      </div>
    </main>
  `,
})
export class ForgotPasswordComponent {
  private readonly authApi = inject(AuthApiService);
  private readonly toast = inject(ToastService);

  readonly isSubmitting = signal<boolean>(false);
  readonly isSubmitted = signal<boolean>(false);
  readonly errorMessage = signal<string | null>(null);

  readonly form = new FormGroup<ForgotPasswordForm>({
    email: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.email],
    }),
  });

  isFieldInvalid(field: keyof ForgotPasswordForm): boolean {
    const ctrl = this.form.controls[field];
    return ctrl.invalid && (ctrl.dirty || ctrl.touched);
  }

  getEmailErrorMessage(): string {
    const ctrl = this.form.controls.email;
    if (ctrl.hasError('required')) return 'Email is required';
    if (ctrl.hasError('email')) return 'Please enter a valid email address';
    return '';
  }

  onSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.isSubmitting.set(true);
    this.errorMessage.set(null);

    this.authApi.forgotPassword({ email: this.form.controls.email.value.trim() }).subscribe({
      next: () => {
        this.isSubmitting.set(false);
        this.isSubmitted.set(true);
        this.toast.success('Password reset instructions sent');
      },
      error: (err: unknown) => {
        this.isSubmitting.set(false);
        if (err instanceof ApiError) {
          this.errorMessage.set(err.friendlyMessage);
        } else {
          this.errorMessage.set('An error occurred. Please try again.');
        }
      },
    });
  }
}
