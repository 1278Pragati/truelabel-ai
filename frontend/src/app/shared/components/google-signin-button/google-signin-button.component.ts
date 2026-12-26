import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  OnInit,
  ViewChild,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { AuthService } from '../../../core/services/auth.service';
import { GoogleIdentityService } from '../../../core/services/google-identity.service';
import { ThemeService } from '../../../core/services/theme.service';
import { ApiError } from '../../../core/models/api-error.model';
import { SpinnerComponent } from '../spinner/spinner.component';

@Component({
  selector: 'app-google-signin-button',
  standalone: true,
  imports: [SpinnerComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (enabled()) {
      <div class="space-y-4">
        <div class="flex items-center gap-3" aria-hidden="true">
          <div class="flex-1 h-0.5 bg-[#21162B]/20 dark:bg-[#FFF5DC]/20"></div>
          <span class="font-mono-data text-[10px] font-bold uppercase tracking-[0.2em] text-[#6C567C] dark:text-[#C9B7DE]">
            OR
          </span>
          <div class="flex-1 h-0.5 bg-[#21162B]/20 dark:bg-[#FFF5DC]/20"></div>
        </div>

        <div class="flex flex-col items-center gap-2">
          @if (authenticating()) {
            <div class="w-full manga-box-sm bg-[#FFF5DC] dark:bg-[#191024] py-2.5 px-4 flex items-center justify-center gap-2 text-xs font-mono-data font-bold uppercase text-[#21162B] dark:text-[#FFE58A]">
              <app-spinner size="sm" label="Signing in with Google..." />
              <span>Signing in with Google...</span>
            </div>
          }
          <div
            #buttonContainer
            class="w-full flex justify-center min-h-[44px]"
            [class.hidden]="authenticating()"
            data-testid="google-signin-container"
          ></div>
          @if (loadFailed()) {
            <p class="text-[11px] font-mono-data text-[#6C567C] dark:text-[#C9B7DE] text-center">
              Google Sign-In could not be loaded right now. Use email &amp; password instead.
            </p>
          }
        </div>
      </div>
    }
  `,
})
export class GoogleSigninButtonComponent implements OnInit {
  private readonly authService = inject(AuthService);
  private readonly googleIdentity = inject(GoogleIdentityService);
  private readonly themeService = inject(ThemeService);

  readonly buttonText = input<'signin_with' | 'signup_with' | 'continue_with'>('continue_with');
  readonly authenticated = output<void>();
  readonly authError = output<string>();

  readonly enabled = signal<boolean>(false);
  readonly authenticating = signal<boolean>(false);
  readonly loadFailed = signal<boolean>(false);

  private containerRef?: ElementRef<HTMLDivElement>;
  private activeClientId: string | null = null;
  private rendered = false;

  @ViewChild('buttonContainer')
  set buttonContainer(ref: ElementRef<HTMLDivElement> | undefined) {
    this.containerRef = ref;
    this.tryRenderButton();
  }

  ngOnInit(): void {
    this.authService.getAuthProviders().subscribe((providers) => {
      if (providers.googleEnabled && providers.googleClientId) {
        this.activeClientId = providers.googleClientId;
        this.enabled.set(true);
        this.tryRenderButton();
      }
    });
  }

  private tryRenderButton(): void {
    if (this.rendered || !this.activeClientId || !this.containerRef?.nativeElement) {
      return;
    }

    this.rendered = true;
    const clientId = this.activeClientId;
    const container = this.containerRef.nativeElement;

    this.googleIdentity
      .loadScript()
      .then(() => {
        const isDark =
          this.themeService.theme() === 'dark' ||
          (this.themeService.theme() === 'system' &&
            typeof window.matchMedia === 'function' &&
            window.matchMedia('(prefers-color-scheme: dark)').matches);

        const availableWidth = container.clientWidth || 320;
        const buttonWidth = Math.max(200, Math.min(400, availableWidth));

        this.googleIdentity.initializeAndRender(
          clientId,
          container,
          (credential) => this.handleCredential(credential),
          {
            type: 'standard',
            theme: isDark ? 'filled_black' : 'outline',
            size: 'large',
            text: this.buttonText(),
            shape: 'rectangular',
            logo_alignment: 'left',
            width: buttonWidth,
          },
        );
      })
      .catch(() => {
        this.loadFailed.set(true);
      });
  }

  private handleCredential(idToken: string): void {
    if (this.authenticating()) {
      return;
    }

    this.authenticating.set(true);
    this.authService.loginWithGoogle(idToken).subscribe({
      next: () => {
        this.authenticating.set(false);
        this.authenticated.emit();
      },
      error: (err: unknown) => {
        this.authenticating.set(false);
        if (err instanceof ApiError) {
          this.authError.emit(err.friendlyMessage);
        } else {
          this.authError.emit('Unable to sign in with Google. Please try again.');
        }
      },
    });
  }
}
