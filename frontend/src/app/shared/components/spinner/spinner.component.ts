import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

@Component({
  selector: 'app-spinner',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div
      role="status"
      [attr.aria-label]="label()"
      class="inline-block animate-spin rounded-full border-2 border-current border-t-transparent text-primary-600"
      [class]="sizeClasses()"
    >
      <span class="sr-only">{{ label() }}</span>
    </div>
  `,
})
export class SpinnerComponent {
  readonly label = input<string>('Loading...');
  readonly size = input<'sm' | 'md' | 'lg'>('md');

  readonly sizeClasses = computed(() => {
    switch (this.size()) {
      case 'sm':
        return 'h-4 w-4 border-2';
      case 'lg':
        return 'h-10 w-10 border-4';
      default:
        return 'h-6 w-6 border-2';
    }
  });
}
