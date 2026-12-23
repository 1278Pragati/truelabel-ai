import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ToastItem, ToastService } from '../../../core/services/toast.service';

@Component({
  selector: 'app-toast-container',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div
      aria-live="polite"
      aria-atomic="false"
      class="pointer-events-none fixed top-4 right-4 z-50 flex flex-col gap-2 max-w-sm w-full"
    >
      @for (toast of toastService.toasts(); track toast.id) {
        <div
          role="status"
          class="pointer-events-auto flex items-start justify-between gap-3 rounded-xl p-4 shadow-lg ring-1 transition-all"
          [class]="toastClasses(toast)"
        >
          <div class="flex items-start gap-2.5">
            <span class="text-base select-none" aria-hidden="true">{{ toastIcon(toast) }}</span>
            <p class="text-sm font-medium leading-snug">{{ toast.message }}</p>
          </div>
          <button
            type="button"
            (click)="toastService.dismiss(toast.id)"
            class="text-gray-400 hover:text-gray-700 focus-visible:outline focus-visible:outline-2 rounded"
            aria-label="Dismiss notification"
          >
            ✕
          </button>
        </div>
      }
    </div>
  `,
})
export class ToastContainerComponent {
  readonly toastService = inject(ToastService);

  toastClasses(toast: ToastItem): string {
    switch (toast.variant) {
      case 'success':
        return 'bg-green-50 text-green-900 ring-green-200';
      case 'error':
        return 'bg-red-50 text-red-900 ring-red-200';
      default:
        return 'bg-blue-50 text-blue-900 ring-blue-200';
    }
  }

  toastIcon(toast: ToastItem): string {
    switch (toast.variant) {
      case 'success':
        return '✅';
      case 'error':
        return '❌';
      default:
        return 'ℹ️';
    }
  }
}
