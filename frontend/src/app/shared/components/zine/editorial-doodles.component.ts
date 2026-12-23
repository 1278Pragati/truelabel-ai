import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'app-sparkle-doodle',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg viewBox="0 0 64 64" class="w-full h-full" aria-hidden="true">
      <path
        d="M32 4 L37 26 L58 32 L37 38 L32 60 L27 38 L6 32 L27 26 Z"
        [attr.fill]="color()"
        stroke="#21162B"
        stroke-width="3"
        stroke-linejoin="round"
      />
    </svg>
  `,
})
export class SparkleDoodleComponent {
  readonly color = input<string>('#FFE58A');
}
