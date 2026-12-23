import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthApiService } from '../../../api/auth-api.service';
import { ToastService } from '../../../core/services/toast.service';
import { SpinnerComponent } from '../../../shared/components/spinner/spinner.component';
import { ApiError } from '../../../core/models/api-error.model';

interface ResetPasswordForm {
  newPassword: FormControl<string>;
  confirmPassword: FormControl<string>;
}

export const passwordMatchValidator: ValidatorFn = (
  control: AbstractControl,
): ValidationErrors | null => {
  const newPassword = control.get('newPassword');
  const confirmPassword = control.get('confirmPassword');
  if (newPassword && confirmPassword && newPassword.value !== confirmPassword.value) {
    return { passwordMismatch: true };
  }
  return null;
};

@Component({
  selector: 'app-reset-password',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, SpinnerComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="min-h-screen flex items-center justify-center px-4 py-12">
      <div class="w-full max-w-md manga-box-lg bg-[#FFFDF5] dark:bg-[#261836] overflow-hidden">
        <div class="halftone-lavender border-b-[3px] border-[#21162B] px-8 py-6 text-[#21162B]">
          <span class="bg-[#FFE58A] border-2 border-[#21162B] px-2.5 py-0.5 font-mono-data text-[10px] font-bold uppercase -rotate-1 inline-block">
            SECURITY UPDATE
          </span>
          <h1 class="font-display text-5xl leading-none mt-2">NEW PASSWORD</h1>
          <p class="font-masthead text-xs font-bold mt-1">
            Enter and confirm your new password below.
          </p>
        </div>

        <div class="p-8 space-y-6">
          @if (!token()) {
            <div role="alert" class="manga-box bg-[#FFE58A] text-[#21162B] p-5 space-y-3">
              <p class="font-display text-2xl leading-none">MISSING OR INVALID TOKEN</p>
              <p class="text-xs font-bold leading-relaxed">
                No reset token found in the URL. Please request a new password reset link.
              </p>
              <a
                routerLink="/forgot-password"
                class="inline-block manga-box-sm bg-[#FFF5DC] px-3 py-1.5 font-mono-data text-[10px] font-bold uppercase"
              >
                Request reset link
              </a>
            </div>
          } @else {
            @if (errorMessage()) {
              <div role="alert" class="manga-box-sm bg-[#FF557C] text-[#21162B] p-3.5 text-xs font-bold">
                {{ errorMessage() }}
              </div>
            }

            <form [formGroup]="form" (ngSubmit)="onSubmit()" class="space-y-5" novalidate>
              <div>
                <label for="newPassword" class="block font-mono-data text-[10px] font-bold uppercase tracking-[0.14em] text-[#21162B] dark:text-[#FFE58A]">New Password</label>
                <div class="mt-1.5 relative">
                  <input
                    id="newPassword"
                    [type]="showPassword() ? 'text' : 'password'"
                    formControlName="newPassword"
                    autocomplete="new-password"
                    class="block w-full border-[2.5px] border-[#21162B] dark:border-[#B9A5FF] bg-[#FFF5DC] dark:bg-[#191024] px-3.5 py-2.5 pr-14 text-[#21162B] dark:text-[#FFF5DC] focus:outline-hidden focus:ring-2 focus:ring-[#8528E8] text-sm font-medium"
                    [class.border-[#FF557C]]="isFieldInvalid('newPassword')"
                  />
                  <button
                    type="button"
                    (click)="showPassword.set(!showPassword())"
                    class="absolute inset-y-0 right-0 flex items-center pr-3 font-mono-data text-[10px] font-bold uppercase text-[#8528E8] dark:text-[#FFE58A]"
                  >
                    {{ showPassword() ? 'Hide' : 'Show' }}
                  </button>
                </div>
                <p class="mt-1 font-mono-data text-[11px] text-[#6C567C] dark:text-[#C9B7DE]">
                  Min 8 chars · 1 letter + 1 number
                </p>
                @if (isFieldInvalid('newPassword')) {
                  <p class="mt-1 text-xs font-bold text-[#FF557C]" role="alert">
                    {{ getNewPasswordErrorMessage() }}
                  </p>
                }
              </div>

              <div>
                <label for="confirmPassword" class="block font-mono-data text-[10px] font-bold uppercase tracking-[0.14em] text-[#21162B] dark:text-[#FFE58A]">Confirm Password</label>
                <div class="mt-1.5">
                  <input
                    id="confirmPassword"
                    [type]="showPassword() ? 'text' : 'password'"
                    formControlName="confirmPassword"
                    autocomplete="new-password"
                    class="block w-full border-[2.5px] border-[#21162B] dark:border-[#B9A5FF] bg-[#FFF5DC] dark:bg-[#191024] px-3.5 py-2.5 text-[#21162B] dark:text-[#FFF5DC] focus:outline-hidden focus:ring-2 focus:ring-[#8528E8] text-sm font-medium"
                    [class.border-[#FF557C]]="isConfirmInvalid()"
                  />
                </div>
                @if (isConfirmInvalid()) {
                  <p class="mt-1 text-xs font-bold text-[#FF557C]" role="alert">
                    {{ getConfirmPasswordErrorMessage() }}
                  </p>
                }
              </div>

              <button
                type="submit"
                [disabled]="isSubmitting()"
                class="w-full manga-btn bg-[#8528E8] hover:bg-[#7218D1] text-[#FFF5DC] py-3 font-display text-2xl tracking-wider uppercase flex justify-center items-center gap-2 disabled:opacity-50"
              >
                @if (isSubmitting()) {
                  <app-spinner size="sm" label="Updating password..." />
                  <span>UPDATING...</span>
                } @else {
                  <span>RESET PASSWORD ★</span>
                }
              </button>
            </form>

            <p class="text-center text-sm text-[#3F2B50] dark:text-[#E4D4F7] pt-3 border-t-2 border-dashed border-[#21162B]/20 dark:border-[#FFF5DC]/20">
              <a routerLink="/login" class="font-bold text-[#8528E8] dark:text-[#FFE58A] underline">← Back to sign in</a>
            </p>
          }
        </div>
      </div>
    </main>
  `,
})
export class ResetPasswordComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly authApi = inject(AuthApiService);
  private readonly toast = inject(ToastService);

  readonly token = signal<string | null>(null);
  readonly showPassword = signal<boolean>(false);
  readonly isSubmitting = signal<boolean>(false);
  readonly errorMessage = signal<string | null>(null);

  readonly form = new FormGroup<ResetPasswordForm>(
    {
      newPassword: new FormControl('', {
        nonNullable: true,
        validators: [
          Validators.required,
          Validators.minLength(8),
          Validators.maxLength(72),
          Validators.pattern(/^(?=.*[A-Za-z])(?=.*\d).+$/),
        ],
      }),
      confirmPassword: new FormControl('', {
        nonNullable: true,
        validators: [Validators.required],
      }),
    },
    { validators: [passwordMatchValidator] },
  );

  ngOnInit(): void {
    const rawToken = this.route.snapshot.queryParamMap.get('token');
    this.token.set(rawToken && rawToken.trim() ? rawToken.trim() : null);
  }

  isFieldInvalid(field: 'newPassword'): boolean {
    const ctrl = this.form.controls[field];
    return ctrl.invalid && (ctrl.dirty || ctrl.touched);
  }

  isConfirmInvalid(): boolean {
    const ctrl = this.form.controls.confirmPassword;
    return (
      (ctrl.invalid && (ctrl.dirty || ctrl.touched)) ||
      (this.form.hasError('passwordMismatch') && (ctrl.dirty || ctrl.touched))
    );
  }

  getNewPasswordErrorMessage(): string {
    const ctrl = this.form.controls.newPassword;
    if (ctrl.hasError('required')) return 'New password is required';
    if (ctrl.hasError('minlength')) return 'Password must be at least 8 characters';
    if (ctrl.hasError('pattern')) return 'Password must contain at least 1 letter and 1 digit';
    return '';
  }

  getConfirmPasswordErrorMessage(): string {
    const ctrl = this.form.controls.confirmPassword;
    if (ctrl.hasError('required')) return 'Please confirm your new password';
    if (this.form.hasError('passwordMismatch')) return 'Passwords do not match';
    return '';
  }

  onSubmit(): void {
    if (!this.token()) return;

    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.isSubmitting.set(true);
    this.errorMessage.set(null);

    this.authApi
      .resetPassword({
        token: this.token()!,
        newPassword: this.form.controls.newPassword.value,
      })
      .subscribe({
        next: () => {
          this.isSubmitting.set(false);
          this.toast.success('Password successfully reset. Please sign in with your new password.');
          this.router.navigate(['/login']);
        },
        error: (err: unknown) => {
          this.isSubmitting.set(false);
          if (err instanceof ApiError) {
            this.errorMessage.set(err.friendlyMessage);
          } else {
            this.errorMessage.set('Failed to reset password. The link may have expired.');
          }
        },
      });
  }
}
