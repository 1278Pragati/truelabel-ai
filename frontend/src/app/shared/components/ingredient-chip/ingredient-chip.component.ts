import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';
import { CdkConnectedOverlay, CdkOverlayOrigin } from '@angular/cdk/overlay';
import { AdditiveInsight } from '../../../core/models/product.model';
import { getAdditiveRiskColors } from '../../../core/utils/insight-ui.util';

export type IngredientChipType = 'STANDARD' | 'ALLERGEN' | 'MAY_CONTAIN' | 'ADDITIVE' | 'HIDDEN_SUGAR';

@Component({
  selector: 'app-ingredient-chip',
  standalone: true,
  imports: [CdkConnectedOverlay, CdkOverlayOrigin],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span class="inline-flex items-center">
      @if (type() === 'ADDITIVE' && additive()) {
        <button
          type="button"
          cdkOverlayOrigin
          #trigger="cdkOverlayOrigin"
          (click)="togglePopover()"
          (keydown.escape)="isOpen.set(false)"
          class="inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-medium border shadow-2xs transition-all focus-visible:outline focus-visible:outline-2 cursor-pointer"
          [class]="additiveColors().bg + ' ' + additiveColors().text + ' ' + additiveColors().border"
          [attr.aria-expanded]="isOpen()"
        >
          <span class="font-bold">{{ additive()?.code }}</span>
          <span>{{ name() }}</span>
          <span class="px-1.5 py-0.2 rounded-full text-2xs font-black uppercase tracking-wider" [class]="additiveColors().badge">
            {{ additive()?.concern }}
          </span>
          <span class="text-xs select-none opacity-60">ℹ️</span>
        </button>

        <!-- CDK Overlay for Additive Health Note -->
        <ng-template
          cdkConnectedOverlay
          [cdkConnectedOverlayOrigin]="trigger"
          [cdkConnectedOverlayOpen]="isOpen()"
          [cdkConnectedOverlayHasBackdrop]="true"
          cdkConnectedOverlayBackdropClass="cdk-overlay-transparent-backdrop"
          (backdropClick)="isOpen.set(false)"
        >
          <div
            role="tooltip"
            class="z-50 max-w-xs rounded-xl bg-gray-900 p-3 text-xs text-white shadow-xl ring-1 ring-white/10"
          >
            <div class="flex items-center justify-between pb-1 mb-1 border-b border-gray-700">
              <span class="font-bold text-amber-400">{{ additive()?.code }} – {{ additive()?.name }}</span>
              <span class="text-2xs uppercase px-1 rounded bg-gray-800">{{ additive()?.concern }} RISK</span>
            </div>
            <p class="leading-relaxed text-gray-200">
              {{ additive()?.note || 'No specific health concern recorded.' }}
            </p>
            @if (additive()?.source) {
              <p class="mt-1 text-2xs text-gray-400">
                Source: {{ additive()!.source }}
              </p>
            }
            @if (additive()?.aliases && additive()!.aliases!.length > 0) {
              <p class="mt-1.5 text-2xs text-gray-400">
                Aliases: {{ additive()!.aliases!.join(', ') }}
              </p>
            }
          </div>
        </ng-template>
      } @else if (type() === 'ALLERGEN') {
        <span
          class="inline-flex items-center gap-1 rounded-full bg-red-100 text-red-900 border border-red-300 px-3 py-1 text-xs font-bold shadow-2xs"
        >
          <span aria-hidden="true">⚠️</span>
          <span>{{ name() }}</span>
          <span class="text-2xs uppercase font-extrabold text-red-700">Allergen</span>
        </span>
      } @else if (type() === 'MAY_CONTAIN') {
        <span
          class="inline-flex items-center gap-1 rounded-full bg-amber-50 text-amber-900 border border-dashed border-amber-400 px-3 py-1 text-xs font-medium shadow-2xs"
        >
          <span aria-hidden="true">⚡</span>
          <span>{{ name() }}</span>
          <span class="text-2xs uppercase text-amber-700 italic">Traces</span>
        </span>
      } @else if (type() === 'HIDDEN_SUGAR') {
        <span
          class="inline-flex items-center gap-1 rounded-full bg-orange-100 text-orange-950 border border-orange-300 px-3 py-1 text-xs font-semibold shadow-2xs"
        >
          <span aria-hidden="true">🍬</span>
          <span>{{ name() }}</span>
          <span class="text-2xs uppercase text-orange-800">Added Sugar</span>
        </span>
      } @else {
        <span
          class="inline-flex items-center rounded-full bg-gray-100 text-gray-800 border border-gray-200 px-3 py-1 text-xs font-medium"
        >
          {{ name() }}
          @if (percentage() !== null && percentage() !== undefined) {
            <span class="ml-1 text-gray-500 font-normal">({{ percentage() }}%)</span>
          }
        </span>
      }
    </span>
  `,
})
export class IngredientChipComponent {
  readonly name = input.required<string>();
  readonly type = input<IngredientChipType>('STANDARD');
  readonly additive = input<AdditiveInsight | null | undefined>(null);
  readonly percentage = input<number | null | undefined>(null);

  readonly isOpen = signal<boolean>(false);

  readonly additiveColors = computed(() => getAdditiveRiskColors(this.additive()?.concern));

  togglePopover(): void {
    this.isOpen.update((v) => !v);
  }
}
