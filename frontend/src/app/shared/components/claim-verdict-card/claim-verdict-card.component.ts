import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { ClaimVerdict } from '../../../core/models/product.model';
import { getClaimVerdictVisuals } from '../../../core/utils/insight-ui.util';

@Component({
  selector: 'app-claim-verdict-card',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="h-full rounded-xl border border-gray-200 dark:border-slate-700 bg-white dark:bg-slate-800/80 p-4 shadow-2xs space-y-2">
      <div class="flex items-start justify-between gap-2">
        <h4 class="font-bold text-sm text-gray-900 dark:text-slate-100 leading-snug">
          "{{ claim().claimText }}"
        </h4>
        <span
          class="shrink-0 text-xs font-black uppercase px-2.5 py-0.5 rounded-full border shadow-2xs select-none"
          [class]="visuals().badgeClasses"
        >
          {{ visuals().icon }}
        </span>
      </div>

      @if (claim().reasoning) {
        <p class="text-xs text-gray-600 dark:text-slate-300 leading-relaxed pt-2 border-t border-gray-100 dark:border-slate-700/70">
          {{ claim().reasoning }}
        </p>
      }
    </div>
  `,
})
export class ClaimVerdictCardComponent {
  readonly claim = input.required<ClaimVerdict>();

  readonly visuals = computed(() => getClaimVerdictVisuals(this.claim().verdict));
}
