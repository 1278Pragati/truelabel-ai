import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';
import { ApiError } from '../../../core/models/api-error.model';
import { SpinnerComponent } from '../../../shared/components/spinner/spinner.component';
import { MascotSnackComponent } from '../../../shared/components/zine/mascot-snack.component';
import { GoogleSigninButtonComponent } from '../../../shared/components/google-signin-button/google-signin-button.component';

interface LoginForm {
  email: FormControl<string>;
  password: FormControl<string>;
}

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    SpinnerComponent,
    MascotSnackComponent,
    GoogleSigninButtonComponent,
  ],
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
              Welcome back, reader! ★
            </div>
          </div>
        </div>

        <!-- Right Cream Form Panel -->
        <div class="md:col-span-7 p-8 sm:p-10 space-y-6">
          <div>
            <span class="font-mono-data text-[10px] font-bold uppercase tracking-[0.18em] text-[#8528E8] dark:text-[#54DCE0]">
              READER LOGIN
            </span>
            <h2 class="font-display text-4xl text-[#21162B] dark:text-[#FFF5DC] tracking-wide mt-0.5">
              SIGN IN TO YOUR ACCOUNT
            </h2>
          </div>

          @if (generalError()) {
            <div role="alert" class="manga-box-sm bg-[#FF557C] text-[#21162B] p-3.5 text-xs font-bold">
              {{ generalError() }}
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
                  aria-describedby="email-error"
                  [attr.aria-invalid]="isFieldInvalid('email')"
                  class="block w-full border-[2.5px] border-[#21162B] dark:border-[#B9A5FF] bg-[#FFF5DC] dark:bg-[#191024] px-3.5 py-2.5 text-[#21162B] dark:text-[#FFF5DC] focus:outline-hidden focus:ring-2 focus:ring-[#8528E8] text-sm font-medium"
                  [class.border-[#FF557C]]="isFieldInvalid('email')"
                  placeholder="name@example.com"
                />
              </div>
              @if (isFieldInvalid('email')) {
                <p id="email-error" class="mt-1 text-xs font-bold text-[#FF557C]" role="alert">
                  {{ getEmailErrorMessage() }}
                </p>
              }
            </div>

            <div>
              <div class="flex items-center justify-between">
                <label for="password" class="block font-mono-data text-[10px] font-bold uppercase tracking-[0.14em] text-[#21162B] dark:text-[#FFE58A]">Password</label>
                <a routerLink="/forgot-password" class="text-xs font-bold text-[#8528E8] dark:text-[#54DCE0] hover:underline">
                  Forgot password?
                </a>
              </div>
              <div class="mt-1.5 relative">
                <input
                  id="password"
                  [type]="showPassword() ? 'text' : 'password'"
                  formControlName="password"
                  autocomplete="current-password"
                  aria-describedby="password-error"
                  [attr.aria-invalid]="isFieldInvalid('password')"
                  class="block w-full border-[2.5px] border-[#21162B] dark:border-[#B9A5FF] bg-[#FFF5DC] dark:bg-[#191024] px-3.5 py-2.5 pr-14 text-[#21162B] dark:text-[#FFF5DC] focus:outline-hidden focus:ring-2 focus:ring-[#8528E8] text-sm font-medium"
                  [class.border-[#FF557C]]="isFieldInvalid('password')"
                />
                <button
                  type="button"
                  (click)="togglePasswordVisibility()"
                  class="absolute inset-y-0 right-0 flex items-center pr-3 font-mono-data text-[10px] font-bold uppercase text-[#8528E8] dark:text-[#FFE58A]"
                  [attr.aria-label]="showPassword() ? 'Hide password' : 'Show password'"
                >
                  {{ showPassword() ? 'Hide' : 'Show' }}
                </button>
              </div>
              @if (isFieldInvalid('password')) {
                <p id="password-error" class="mt-1 text-xs font-bold text-[#FF557C]" role="alert">
                  {{ getPasswordErrorMessage() }}
                </p>
              }
            </div>

            <button
              type="submit"
              [disabled]="submitting()"
              class="w-full manga-btn bg-[#FFE58A] hover:bg-[#FF873D] text-[#21162B] py-3 font-display text-2xl tracking-wider uppercase flex justify-center items-center gap-2 disabled:opacity-50"
            >
              @if (submitting()) {
                <app-spinner size="sm" label="Signing in..." />
                <span>SIGNING IN...</span>
              } @else {
                <span>SIGN IN →</span>
              }
            </button>
          </form>

          <app-google-signin-button
            buttonText="continue_with"
            (authenticated)="onGoogleAuthenticated()"
            (authError)="generalError.set($event)"
          />

          <p class="text-center text-sm text-[#3F2B50] dark:text-[#E4D4F7] pt-3 border-t-2 border-dashed border-[#21162B]/20 dark:border-[#FFF5DC]/20">
            New to the magazine?
            <a routerLink="/register" class="font-bold text-[#8528E8] dark:text-[#FFE58A] underline">
              Register now
            </a>
          </p>
        </div>
      </div>
    </main>
  `,
})
export class LoginComponent {
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly toastService = inject(ToastService);

  readonly submitting = signal<boolean>(false);
  readonly showPassword = signal<boolean>(false);
  readonly generalError = signal<string | null>(null);

  readonly form = new FormGroup<LoginForm>({
    email: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.email, Validators.maxLength(255)],
    }),
    password: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required],
    }),
  });

  togglePasswordVisibility(): void {
    this.showPassword.update((val) => !val);
  }

  isFieldInvalid(fieldName: keyof LoginForm): boolean {
    const control = this.form.controls[fieldName];
    return control.invalid && (control.touched || control.dirty);
  }

  getEmailErrorMessage(): string {
    const control = this.form.controls.email;
    if (control.hasError('required')) return 'Email is required';
    if (control.hasError('email')) return 'Please enter a valid email address';
    if (control.hasError('maxlength')) return 'Email cannot exceed 255 characters';
    if (control.hasError('serverError')) return control.getError('serverError');
    return 'Invalid email';
  }

  getPasswordErrorMessage(): string {
    const control = this.form.controls.password;
    if (control.hasError('required')) return 'Password is required';
    if (control.hasError('serverError')) return control.getError('serverError');
    return 'Invalid password';
  }

  onGoogleAuthenticated(): void {
    this.generalError.set(null);
    this.toastService.success('Logged in with Google');
    const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl') || '/scan';
    this.router.navigateByUrl(returnUrl);
  }

  onSubmit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.submitting()) {
      return;
    }

    this.submitting.set(true);
    this.generalError.set(null);

    const values = this.form.getRawValue();

    this.authService
      .login({
        email: values.email.trim(),
        password: values.password,
      })
      .subscribe({
        next: () => {
          this.submitting.set(false);
          this.toastService.success('Logged in successfully');
          const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl') || '/scan';
          this.router.navigateByUrl(returnUrl);
        },
        error: (err: unknown) => {
          this.submitting.set(false);
          if (err instanceof ApiError) {
            if (err.fieldErrors) {
              if (err.fieldErrors['email']) {
                this.form.controls.email.setErrors({ serverError: err.fieldErrors['email'] });
              }
              if (err.fieldErrors['password']) {
                this.form.controls.password.setErrors({ serverError: err.fieldErrors['password'] });
              }
            }
            this.generalError.set(err.friendlyMessage);
          } else {
            this.generalError.set('Unable to sign in. Please try again.');
          }
        },
      });
  }
}
