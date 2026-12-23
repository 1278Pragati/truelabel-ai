import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'app-skeleton',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div
      aria-hidden="true"
      class="animate-pulse rounded bg-gray-200"
      [class]="className()"
    ></div>
  `,
})
export class SkeletonComponent {
  readonly className = input<string>('h-4 w-full');
}
