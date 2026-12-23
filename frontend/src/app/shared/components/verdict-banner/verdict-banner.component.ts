import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ConfidenceLevel, PersonalizedReason, SafetyVerdict } from '../../../core/models/product.model';
import { getConfidenceVisuals, getReasonTypeVisuals, getVerdictVisuals } from '../../../core/utils/insight-ui.util';

@Component({
  selector: 'app-verdict-banner',
  standalone: true,
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div
      role="region"
      aria-label="Personalized Safety Verdict"
      class="manga-box-lg p-5 sm:p-6 transition-all"
      [class]="visuals().bgClasses + ' ' + visuals().borderClasses"
    >
      <div class="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div class="flex items-center gap-4">
          <span class="flex h-14 w-14 shrink-0 items-center justify-center bg-[#FFFDF5] border-2 border-[#21162B] shadow-[3px_3px_0_#21162B] text-3xl -rotate-3 select-none" aria-hidden="true">{{ visuals().icon }}</span>
          <div>
            <div class="flex flex-wrap items-center gap-2 mb-0.5">
              <span class="font-mono-data text-[10px] font-bold uppercase tracking-[0.18em] text-[#21162B] dark:text-[#FFE58A]">PERSONAL VERDICT</span>
              <span class="ink-stamp text-[10px] px-2 py-0.5 bg-[#FFFDF5]" [class]="visuals().textClasses">
                {{ effectiveVerdict() || 'UNKNOWN' }}
              </span>
              @if (confidenceVisuals(); as cv) {
                <span
                  data-testid="confidence-badge"
                  class="font-mono-data text-[10px] font-bold uppercase px-2 py-0.5 border-2 border-[#21162B]"
                  [class]="cv.badgeClasses"
                >
                  {{ cv.label }}
                </span>
              }
            </div>
            <h2 class="font-display text-3xl sm:text-4xl leading-none tracking-wide" [class]="visuals().textClasses">
              {{ visuals().label }}
            </h2>
          </div>
        </div>

        @if (reasons().length > 0 || dataGaps().length > 0) {
          <button
            type="button"
            (click)="toggleExpanded()"
            class="self-start sm:self-auto manga-btn bg-[#FFFDF5] text-[#21162B] font-mono-data text-[10px] font-bold uppercase tracking-wider px-4 py-2"
            [attr.aria-expanded]="expanded()"
          >
            {{ expanded() ? 'Hide details −' : 'View details (' + (reasons().length + dataGaps().length) + ') +' }}
          </button>
        }
      </div>

      <!-- Expandable reasons list -->
      @if (expanded() && reasons().length > 0) {
        <div class="mt-4 pt-4 border-t-2 border-dashed border-[#21162B]/30 dark:border-[#FFF5DC]/30 space-y-2">
          <h3 class="font-mono-data text-[10px] font-bold uppercase tracking-widest text-[#21162B] dark:text-[#FFE58A]">Detailed Reasons</h3>
          <ul class="space-y-2">
            @for (reason of reasons(); track $index) {
              <li class="flex items-start gap-2.5 text-sm text-[#21162B] dark:text-[#FFF5DC] bg-[#FFFDF5]/80 dark:bg-[#191024]/70 border-2 border-[#21162B] px-3 py-2">
                <span class="font-bold select-none shrink-0" aria-hidden="true">
                  {{ reason.severity === 'AVOID' ? '⛔' : reason.severity === 'CAUTION' ? '⚠️' : 'ℹ️' }}
                </span>
                <span class="flex-1 text-xs leading-relaxed">
                  <strong class="font-mono-data font-bold text-[10px] uppercase px-1.5 py-0.5 border border-[#21162B] mr-1.5"
                    [class]="reason.severity === 'AVOID' ? 'bg-[#FF557C] text-[#21162B]' : 'bg-[#FFE58A] text-[#21162B]'">
                    {{ reason.severity }}
                  </strong>
                  @if (reason.type) {
                    <span class="inline-block font-mono-data text-[10px] font-bold px-1.5 py-0.5 border border-[#21162B] mr-1.5"
                      [class]="getReasonTypeVisuals(reason.type).badgeClasses">
                      {{ getReasonTypeVisuals(reason.type).label }}
                    </span>
                  }
                  {{ reason.message }}
                </span>
              </li>
            }
          </ul>
        </div>
      }

      @if (expanded() && dataGaps().length > 0) {
        <div class="mt-3 pt-3 border-t-2 border-dashed border-[#21162B]/30 space-y-1.5">
          <h3 class="font-mono-data text-[10px] font-bold uppercase tracking-wider text-amber-900 dark:text-[#FFE58A]">Identified Data Gaps</h3>
          <ul class="space-y-1">
            @for (gap of dataGaps(); track $index) {
              <li class="flex items-center gap-2 text-xs font-medium text-[#21162B] dark:text-[#FFE58A]">
                <span aria-hidden="true">⚠️</span>
                <span>{{ gap }}</span>
              </li>
            }
          </ul>
        </div>
      }

      <!-- Profile CTA when not configured -->
      @if (!hasProfile()) {
        <div class="mt-4 pt-3 border-t-2 border-dashed border-[#21162B]/25 flex flex-wrap items-center justify-between gap-2 text-xs text-[#21162B] dark:text-[#FFF5DC]">
          <span class="font-medium">Set your allergies and dietary limits for tailor-made safety checks.</span>
          <a
            routerLink="/profile"
            class="manga-btn bg-[#8528E8] text-[#FFF5DC] px-3 py-1 font-mono-data text-[10px] font-bold uppercase"
          >
            Configure Profile →
          </a>
        </div>
      }

      <!-- Regulatory Disclaimer (always visible) -->
      <p class="mt-3 font-mono-data text-[10px] text-[#3F2B50] dark:text-[#C9B7DE]">
        {{ disclaimer() || 'Informational only, not medical advice.' }}
      </p>
    </div>
  `,
})
export class VerdictBannerComponent {
  readonly verdict = input<SafetyVerdict | string | null | undefined>('UNKNOWN');
  readonly reasons = input<PersonalizedReason[]>([]);
  readonly disclaimer = input<string>('Informational only, not medical advice.');
  readonly hasProfile = input<boolean>(true);
  readonly confidence = input<ConfidenceLevel | string | null | undefined>();
  readonly dataGaps = input<string[]>([]);

  readonly expanded = signal<boolean>(false);

  readonly effectiveVerdict = computed(() => {
    const raw = this.verdict();
    const conf = this.confidence()?.toUpperCase();
    if (conf === 'LOW' && raw?.toUpperCase() === 'SAFE') {
      return 'DATA_GAP';
    }
    return raw;
  });

  readonly visuals = computed(() => getVerdictVisuals(this.effectiveVerdict()));
  readonly confidenceVisuals = computed(() => getConfidenceVisuals(this.confidence()));
  readonly getReasonTypeVisuals = getReasonTypeVisuals;

  toggleExpanded(): void {
    this.expanded.update((v) => !v);
  }
}
