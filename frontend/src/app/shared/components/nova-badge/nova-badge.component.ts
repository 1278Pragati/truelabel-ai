import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { getNovaVisuals } from '../../../core/utils/insight-ui.util';

@Component({
  selector: 'app-nova-badge',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex h-full items-start gap-3.5 rounded-xl border border-gray-200 dark:border-slate-700 bg-white dark:bg-slate-800/90 p-4 shadow-2xs">
      <div
        class="flex h-11 px-2.5 shrink-0 items-center justify-center rounded-lg font-black text-2xs tracking-wider uppercase shadow-xs select-none"
        [class]="visuals().colorClass"
      >
        {{ visuals().title }}
      </div>
      <div class="min-w-0">
        <h4 class="text-2xs font-bold text-gray-500 dark:text-slate-400 uppercase tracking-wider">
          How Processed Is This?
        </h4>
        <p class="text-sm font-bold text-gray-900 dark:text-slate-100 mt-0.5">
          {{ visuals().plainLabel }}
        </p>
        <p class="text-xs text-gray-600 dark:text-slate-400 mt-0.5 leading-snug">
          {{ visuals().description }}
        </p>
        @if (reasoning()) {
          <p class="text-xs text-gray-700 dark:text-slate-300 mt-2 pt-2 border-t border-gray-100 dark:border-slate-700/70 leading-relaxed">
            {{ reasoning() }}
          </p>
        }
      </div>
    </div>
  `,
})
export class NovaBadgeComponent {
  readonly novaClass = input<number | null | undefined>(null);
  readonly reasoning = input<string | null | undefined>(null);

  readonly visuals = computed(() => getNovaVisuals(this.novaClass()));
}
