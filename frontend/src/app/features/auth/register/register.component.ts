import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';
import { ApiError } from '../../../core/models/api-error.model';
import { SpinnerComponent } from '../../../shared/components/spinner/spinner.component';
import { MascotSnackComponent } from '../../../shared/components/zine/mascot-snack.component';
import { GoogleSigninButtonComponent } from '../../../shared/components/google-signin-button/google-signin-button.component';

interface RegisterForm {
  displayName: FormControl<string>;
  email: FormControl<string>;
  password: FormControl<string>;
}

export function passwordComplexityValidator(control: AbstractControl): ValidationErrors | null {
  const value = control.value;
  if (!value) return null;
  // Match backend regexp: ^(?=.*[A-Za-z])(?=.*\d).{8,}$
  const hasLetter = /[A-Za-z]/.test(value);
  const hasDigit = /\d/.test(value);
  const validLength = value.length >= 8;

  if (!hasLetter || !hasDigit || !validLength) {
    return {
      passwordPattern: 'Password must be at least 8 characters and contain at least one letter and one digit.',
    };
  }
  return null;
}

@Component({
  selector: 'app-register',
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
        <!-- Left Saturated Hot-Pink Magazine Cover Panel -->
        <div class="md:col-span-5 halftone-pink p-8 flex flex-col justify-between gap-6 border-b-[3px] md:border-b-0 md:border-r-[3px] border-[#21162B] text-[#21162B] relative">
          <div class="flex items-center justify-between">
            <span class="bg-[#FFE58A] text-[#21162B] border-2 border-[#21162B] px-2.5 py-0.5 font-mono-data text-[10px] font-bold uppercase -rotate-2">
              NEW READER
            </span>
            <span class="font-mono-data text-[10px] font-bold uppercase tracking-[0.2em]">
              FREE
            </span>
          </div>

          <div class="space-y-2">
            <h1 class="font-display text-6xl sm:text-7xl leading-[0.84] text-[#FFF5DC] drop-shadow-[4px_4px_0_#21162B]">
              TRUE<span class="block font-editorial italic text-[#FFE58A] text-5xl sm:text-6xl">label</span>
            </h1>
            <p class="font-masthead text-sm font-bold text-[#21162B] leading-snug">
              Join the club — decode every snack label in seconds!
            </p>
          </div>

          <div class="flex items-end gap-3">
            <div class="w-24 h-24 shrink-0">
              <app-mascot-snack bgColor="#54DCE0" />
            </div>
            <div class="speech-bubble px-3 py-2 text-[11px] font-bold leading-tight">
              Issue #001 awaits! ✦
            </div>
          </div>
        </div>

        <!-- Right Cream Form Panel -->
        <div class="md:col-span-7 p-8 sm:p-10 space-y-6">
          <div>
            <span class="font-mono-data text-[10px] font-bold uppercase tracking-[0.18em] text-[#FF557C]">
              CREATE ACCOUNT
            </span>
            <h2 class="font-display text-4xl text-[#21162B] dark:text-[#FFF5DC] tracking-wide mt-0.5">
              GET YOUR READER PASS
            </h2>
          </div>

          @if (generalError()) {
            <div role="alert" class="manga-box-sm bg-[#FF557C] text-[#21162B] p-3.5 text-xs font-bold">
              {{ generalError() }}
            </div>
          }

          <form [formGroup]="form" (ngSubmit)="onSubmit()" class="space-y-4" novalidate>
            <div>
              <label for="displayName" class="block font-mono-data text-[10px] font-bold uppercase tracking-[0.14em] text-[#21162B] dark:text-[#FFE58A]">
                Display name <span class="font-normal normal-case tracking-normal opacity-75">(optional)</span>
              </label>
              <div class="mt-1">
                <input
                  id="displayName"
                  type="text"
                  formControlName="displayName"
                  autocomplete="name"
                  aria-describedby="displayName-error"
                  [attr.aria-invalid]="isFieldInvalid('displayName')"
                  class="block w-full border-[2.5px] border-[#21162B] dark:border-[#B9A5FF] bg-[#FFF5DC] dark:bg-[#191024] px-3.5 py-2 text-[#21162B] dark:text-[#FFF5DC] focus:outline-hidden focus:ring-2 focus:ring-[#8528E8] text-sm font-medium"
                  [class.border-[#FF557C]]="isFieldInvalid('displayName')"
                  placeholder="Jane Doe"
                />
              </div>
              @if (isFieldInvalid('displayName')) {
                <p id="displayName-error" class="mt-1 text-xs font-bold text-[#FF557C]" role="alert">
                  {{ getDisplayNameErrorMessage() }}
                </p>
              }
            </div>

            <div>
              <label for="email" class="block font-mono-data text-[10px] font-bold uppercase tracking-[0.14em] text-[#21162B] dark:text-[#FFE58A]">Email address</label>
              <div class="mt-1">
                <input
                  id="email"
                  type="email"
                  formControlName="email"
                  autocomplete="email"
                  aria-describedby="email-error"
                  [attr.aria-invalid]="isFieldInvalid('email')"
                  class="block w-full border-[2.5px] border-[#21162B] dark:border-[#B9A5FF] bg-[#FFF5DC] dark:bg-[#191024] px-3.5 py-2 text-[#21162B] dark:text-[#FFF5DC] focus:outline-hidden focus:ring-2 focus:ring-[#8528E8] text-sm font-medium"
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
              <label for="password" class="block font-mono-data text-[10px] font-bold uppercase tracking-[0.14em] text-[#21162B] dark:text-[#FFE58A]">Password</label>
              <div class="mt-1 relative">
                <input
                  id="password"
                  [type]="showPassword() ? 'text' : 'password'"
                  formControlName="password"
                  autocomplete="new-password"
                  aria-describedby="password-error password-hint"
                  [attr.aria-invalid]="isFieldInvalid('password')"
                  class="block w-full border-[2.5px] border-[#21162B] dark:border-[#B9A5FF] bg-[#FFF5DC] dark:bg-[#191024] px-3.5 py-2 pr-14 text-[#21162B] dark:text-[#FFF5DC] focus:outline-hidden focus:ring-2 focus:ring-[#8528E8] text-sm font-medium"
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
              <p id="password-hint" class="mt-1 text-[11px] font-mono-data text-[#6C567C] dark:text-[#C9B7DE]">
                Min 8 chars · 1 letter + 1 number
              </p>
              @if (isFieldInvalid('password')) {
                <p id="password-error" class="mt-1 text-xs font-bold text-[#FF557C]" role="alert">
                  {{ getPasswordErrorMessage() }}
                </p>
              }
            </div>

            <button
              type="submit"
              [disabled]="submitting()"
              class="w-full manga-btn bg-[#8528E8] hover:bg-[#7218D1] text-[#FFF5DC] py-3 font-display text-2xl tracking-wider uppercase flex justify-center items-center gap-2 disabled:opacity-50"
            >
              @if (submitting()) {
                <app-spinner size="sm" label="Creating account..." />
                <span>CREATING ACCOUNT...</span>
              } @else {
                <span>CREATE ACCOUNT ★</span>
              }
            </button>

            <p class="text-center text-[11px] text-[#6C567C] dark:text-[#C9B7DE] leading-relaxed">
              By registering, you acknowledge our
              <a routerLink="/privacy" class="font-bold text-[#8528E8] dark:text-[#54DCE0] underline">
                Privacy Notice, Terms of Use, and strictly necessary cookie policy
              </a>.
            </p>
          </form>

          <app-google-signin-button
            buttonText="signup_with"
            (authenticated)="onGoogleAuthenticated()"
            (authError)="generalError.set($event)"
          />

          <p class="text-center text-sm text-[#3F2B50] dark:text-[#E4D4F7] pt-3 border-t-2 border-dashed border-[#21162B]/20 dark:border-[#FFF5DC]/20">
            Already have an account?
            <a routerLink="/login" class="font-bold text-[#FF557C] dark:text-[#FFE58A] underline">
              Sign in
            </a>
          </p>
        </div>
      </div>
    </main>
  `,
})
export class RegisterComponent {
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  private readonly toastService = inject(ToastService);

  readonly submitting = signal<boolean>(false);
  readonly showPassword = signal<boolean>(false);
  readonly generalError = signal<string | null>(null);

  readonly form = new FormGroup<RegisterForm>({
    displayName: new FormControl('', {
      nonNullable: true,
      validators: [Validators.maxLength(100)],
    }),
    email: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.email, Validators.maxLength(255)],
    }),
    password: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, passwordComplexityValidator],
    }),
  });

  togglePasswordVisibility(): void {
    this.showPassword.update((val) => !val);
  }

  isFieldInvalid(fieldName: keyof RegisterForm): boolean {
    const control = this.form.controls[fieldName];
    return control.invalid && (control.touched || control.dirty);
  }

  getDisplayNameErrorMessage(): string {
    const control = this.form.controls.displayName;
    if (control.hasError('maxlength')) return 'Display name cannot exceed 100 characters';
    if (control.hasError('serverError')) return control.getError('serverError');
    return 'Invalid display name';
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
    if (control.hasError('passwordPattern')) return control.getError('passwordPattern');
    if (control.hasError('serverError')) return control.getError('serverError');
    return 'Invalid password';
  }

  onGoogleAuthenticated(): void {
    this.generalError.set(null);
    this.toastService.success('Signed in with Google!');
    this.router.navigate(['/scan']);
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
      .register({
        email: values.email.trim(),
        password: values.password,
        displayName: values.displayName.trim() || undefined,
      })
      .subscribe({
        next: () => {
          this.submitting.set(false);
          this.toastService.success('Registration successful!');
          this.router.navigate(['/scan']);
        },
        error: (err: unknown) => {
          this.submitting.set(false);
          if (err instanceof ApiError) {
            if (err.fieldErrors) {
              if (err.fieldErrors['displayName']) {
                this.form.controls.displayName.setErrors({ serverError: err.fieldErrors['displayName'] });
              }
              if (err.fieldErrors['email']) {
                this.form.controls.email.setErrors({ serverError: err.fieldErrors['email'] });
              }
              if (err.fieldErrors['password']) {
                this.form.controls.password.setErrors({ serverError: err.fieldErrors['password'] });
              }
            }
            this.generalError.set(err.friendlyMessage);
          } else {
            this.generalError.set('Unable to complete registration. Please try again.');
          }
        },
      });
  }
}
