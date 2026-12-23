import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

@Component({
  selector: 'app-health-gauge',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col items-center text-center">
      <div
        role="progressbar"
        [attr.aria-valuenow]="score()"
        aria-valuemin="0"
        aria-valuemax="100"
        [attr.aria-label]="accessibleLabel()"
        class="relative inline-flex items-center justify-center"
      >
        <svg class="h-28 w-28 -rotate-90 transform" viewBox="0 0 100 100">
          <!-- Background track -->
          <circle
            cx="50"
            cy="50"
            r="42"
            stroke="currentColor"
            stroke-width="7"
            class="text-gray-200 dark:text-slate-700"
            fill="transparent"
          />
          <!-- Progress stroke -->
          <circle
            cx="50"
            cy="50"
            r="42"
            [attr.stroke]="gaugeColor()"
            stroke-width="7"
            stroke-linecap="round"
            [attr.stroke-dasharray]="circumference"
            [attr.stroke-dashoffset]="dashOffset()"
            class="transition-all duration-700 ease-out"
            fill="transparent"
          />
        </svg>

        <div class="absolute inset-0 flex flex-col items-center justify-center px-3">
          <span class="text-2xl font-extrabold leading-none text-gray-900 dark:text-slate-100 tracking-tight">
            {{ score() ?? '--' }}
          </span>
          <span class="mt-1 text-3xs font-bold uppercase tracking-wider text-gray-500 dark:text-slate-400">
            Score / 100
          </span>
        </div>
      </div>
      <p class="mt-2 text-xs font-semibold" [style.color]="gaugeColor()" [attr.title]="missingTooltip()">
        {{ ratingText() }}
      </p>

      @if (confidence()) {
        <div class="relative group mt-1.5 inline-flex items-center">
          <span
            data-testid="confidence-badge"
            class="inline-flex items-center rounded-full px-2.5 py-0.5 text-3xs font-bold uppercase tracking-wider border cursor-help"
            [class.bg-emerald-50]="confidence() === 'HIGH'"
            [class.dark:bg-emerald-950/60]="confidence() === 'HIGH'"
            [class.text-emerald-700]="confidence() === 'HIGH'"
            [class.dark:text-emerald-300]="confidence() === 'HIGH'"
            [class.border-emerald-200]="confidence() === 'HIGH'"
            [class.dark:border-emerald-700/60]="confidence() === 'HIGH'"
            [class.bg-amber-50]="confidence() === 'MEDIUM'"
            [class.dark:bg-amber-950/60]="confidence() === 'MEDIUM'"
            [class.text-amber-700]="confidence() === 'MEDIUM'"
            [class.dark:text-amber-300]="confidence() === 'MEDIUM'"
            [class.border-amber-200]="confidence() === 'MEDIUM'"
            [class.dark:border-amber-700/60]="confidence() === 'MEDIUM'"
            [class.bg-rose-50]="confidence() === 'LOW'"
            [class.dark:bg-rose-950/60]="confidence() === 'LOW'"
            [class.text-rose-700]="confidence() === 'LOW'"
            [class.dark:text-rose-300]="confidence() === 'LOW'"
            [class.border-rose-200]="confidence() === 'LOW'"
            [class.dark:border-rose-700/60]="confidence() === 'LOW'"
            [attr.title]="missingTooltip()"
          >
            {{ confidence() }}
          </span>

          @if (missingTooltip()) {
            <div
              role="tooltip"
              data-testid="missing-nutrients-tooltip"
              class="invisible group-hover:visible absolute z-20 bottom-full left-1/2 -translate-x-1/2 mb-1.5 px-2.5 py-1 text-2xs text-white bg-gray-900 rounded-lg shadow-lg whitespace-nowrap pointer-events-none"
            >
              {{ missingTooltip() }}
            </div>
          }
        </div>
      }
    </div>
  `,
})
export class HealthGaugeComponent {
  readonly score = input<number | null | undefined>(null);
  readonly confidence = input<'HIGH' | 'MEDIUM' | 'LOW' | string | null | undefined>(null);
  readonly missingNutrients = input<string[] | null | undefined>(null);

  readonly circumference = 2 * Math.PI * 42; // ~263.89

  readonly dashOffset = computed(() => {
    const s = this.score();
    if (s === null || s === undefined) return this.circumference;
    const clamped = Math.max(0, Math.min(100, s));
    return this.circumference * (1 - clamped / 100);
  });

  readonly gaugeColor = computed(() => {
    const s = this.score();
    if (s === null || s === undefined) return '#9ca3af'; // gray
    if (s >= 70) return '#16a34a'; // green
    if (s >= 40) return '#eab308'; // yellow
    return '#dc2626'; // red
  });

  readonly ratingText = computed(() => {
    const s = this.score();
    if (s === null || s === undefined) return 'Insufficient data';
    if (s >= 80) return 'Excellent Nutrition';
    if (s >= 65) return 'Good Nutrition';
    if (s >= 50) return 'Moderate Nutrition';
    return 'Poor Nutritional Balance';
  });

  readonly missingTooltip = computed(() => {
    const missing = this.missingNutrients();
    if (!missing || missing.length === 0) return null;
    return `Missing nutrients: ${missing.join(', ')}`;
  });

  readonly accessibleLabel = computed(() => {
    return `Overall product health score: ${this.score() ?? 'unknown'} out of 100. ${this.ratingText()}.`;
  });
}
