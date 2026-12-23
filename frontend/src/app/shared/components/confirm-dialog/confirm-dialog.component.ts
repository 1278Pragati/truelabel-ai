import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { CdkTrapFocus } from '@angular/cdk/a11y';

@Component({
  selector: 'app-confirm-dialog',
  standalone: true,
  imports: [CdkTrapFocus],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div
      role="dialog"
      aria-modal="true"
      [attr.aria-labelledby]="titleId()"
      [attr.aria-describedby]="descriptionId()"
      class="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/50 backdrop-blur-xs"
    >
      <div
        cdkTrapFocus
        cdkTrapFocusAutoCapture
        class="w-full max-w-md rounded-2xl bg-white p-6 shadow-xl ring-1 ring-gray-200"
      >
        <h2 [id]="titleId()" class="text-lg font-semibold text-gray-900">{{ title() }}</h2>
        <p [id]="descriptionId()" class="mt-2 text-sm text-gray-600">{{ message() }}</p>

        <div class="mt-6 flex justify-end gap-3">
          <button
            type="button"
            (click)="cancelled.emit()"
            class="rounded-lg border border-gray-300 bg-white px-4 py-2 text-sm font-semibold text-gray-700 hover:bg-gray-50 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-gray-600"
          >
            {{ cancelText() }}
          </button>
          <button
            type="button"
            (click)="confirmed.emit()"
            class="rounded-lg bg-red-600 px-4 py-2 text-sm font-semibold text-white shadow-sm hover:bg-red-700 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-red-600"
          >
            {{ confirmText() }}
          </button>
        </div>
      </div>
    </div>
  `,
})
export class ConfirmDialogComponent {
  readonly title = input<string>('Confirm Action');
  readonly message = input<string>('Are you sure you want to proceed?');
  readonly confirmText = input<string>('Confirm');
  readonly cancelText = input<string>('Cancel');
  readonly titleId = input<string>('dialog-title');
  readonly descriptionId = input<string>('dialog-desc');

  readonly confirmed = output<void>();
  readonly cancelled = output<void>();
}
