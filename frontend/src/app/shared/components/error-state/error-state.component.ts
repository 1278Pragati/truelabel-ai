import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

@Component({
  selector: 'app-error-state',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div role="alert" class="flex flex-col items-center justify-center py-12 px-4 text-center">
      <div class="mb-3 text-red-500 text-4xl" aria-hidden="true">⚠️</div>
      <h3 class="text-base font-semibold text-gray-900">{{ title() }}</h3>
      <p class="mt-1 text-sm text-gray-600 max-w-md">{{ message() }}</p>
      @if (showRetry()) {
        <button
          type="button"
          (click)="retry.emit()"
          class="mt-4 inline-flex items-center rounded-lg bg-primary-600 px-4 py-2 text-sm font-semibold text-white shadow-sm hover:bg-primary-700 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary-600"
        >
          {{ retryLabel() }}
        </button>
      }
    </div>
  `,
})
export class ErrorStateComponent {
  readonly title = input<string>('Something went wrong');
  readonly message = input<string>('Unable to load information. Please try again.');
  readonly showRetry = input<boolean>(true);
  readonly retryLabel = input<string>('Try again');
  readonly retry = output<void>();
}
