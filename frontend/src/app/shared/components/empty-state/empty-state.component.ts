import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'app-empty-state',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col items-center justify-center py-12 px-4 text-center">
      <div class="mb-3 text-4xl" aria-hidden="true">{{ icon() }}</div>
      <h3 class="text-base font-semibold text-gray-900">{{ title() }}</h3>
      @if (description()) {
        <p class="mt-1 text-sm text-gray-500 max-w-sm">{{ description() }}</p>
      }
    </div>
  `,
})
export class EmptyStateComponent {
  readonly title = input<string>('No data found');
  readonly description = input<string>('');
  readonly icon = input<string>('📦');
}
