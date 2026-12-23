import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { ClaimVerdict } from '../../../core/models/product.model';
import { LearningJourneyComponent } from './learning-journey.component';

@Component({
  selector: 'app-claim-investigation',
  standalone: true,
  imports: [LearningJourneyComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <article class="space-y-6">
      <header class="space-y-1.5 border-b-[3px] border-[#21162B] dark:border-[#FFE58A] pb-4">
        <span class="manga-box-sm bg-[#FF557C] text-[#21162B] px-2.5 py-0.5 font-mono-data text-[10px] font-bold uppercase tracking-widest inline-block -rotate-1">
          05 — Claim Investigation · Fact-Check Desk
        </span>
        <h3 class="font-display text-4xl sm:text-5xl tracking-tight text-[#21162B] dark:text-[#FFF5DC] leading-none">
          FRONT-OF-PACK <span class="font-editorial italic text-[#8528E8] dark:text-[#FF557C]">claims on trial</span>
        </h3>
        <p class="font-editorial italic text-sm sm:text-base text-[#5C434B] dark:text-[#FFE58A]">
          Claim → evidence needed → what the label actually provides → verdict stamp.
        </p>
      </header>

      <app-learning-journey
        lookingAt="Prominent marketing claims printed on the front."
        labelShows="Exact claim wording checked against extracted facts."
        meaning="Whether the claim is backed, contradicted, or unprovable here."
        lesson="Missing proof means Unverifiable—never assume it's true."
      />

      @if (note()) {
        <p class="font-masthead text-sm sm:text-base text-[#3F2B50] dark:text-[#E4D4F7] leading-relaxed">
          {{ note() }}
        </p>
      }

      @if (claims().length === 0) {
        <div class="manga-box bg-[#FFF5DC] dark:bg-[#191024] p-6 text-xs text-[#3F2B50] dark:text-[#E4D4F7] leading-relaxed border-dashed">
          <strong class="font-display text-2xl tracking-wide text-[#21162B] dark:text-[#FFE58A] block mb-1">No Front-of-Pack Claims Detected</strong>
          When shopping, flip past bold words like <em>"natural"</em>, <em>"multigrain"</em>, <em>"real fruit"</em>, or <em>"no added sugar"</em> and verify them directly against the ingredient trail and nutrition ledger.
        </div>
      } @else {
        <div class="space-y-6">
          @for (claim of claims(); track claim.claimText; let idx = $index) {
            <article class="manga-box bg-[#FFFDF5] dark:bg-[#191024] overflow-hidden">
              <!-- Claim Header + Ink Stamp Verdict -->
              <div class="flex flex-wrap items-start justify-between gap-4 p-4 sm:p-5 border-b-2 border-[#21162B]">
                <div class="space-y-1 min-w-0">
                  <span class="font-mono-data text-[10px] font-bold uppercase tracking-widest text-[#8528E8] dark:text-[#B9A5FF] block">
                    Case File #{{ idx + 1 }} · Declared Claim
                  </span>
                  <h4 class="font-editorial text-2xl sm:text-3xl font-bold text-[#21162B] dark:text-[#FFF5DC] leading-snug">
                    “{{ claim.claimText }}”
                  </h4>
                </div>
                <span class="shrink-0 ink-stamp border-2 border-[#21162B] shadow-[3px_3px_0_#21162B] px-3 py-1.5 font-mono-data text-xs font-extrabold uppercase -rotate-2" [class]="stampClass(claim.verdict)">
                  {{ stampLabel(claim.verdict) }}
                </span>
              </div>

              <!-- Color-Coded Claim → Evidence → Finding Comic Strip -->
              <div class="grid grid-cols-1 md:grid-cols-3 divide-y-2 md:divide-y-0 md:divide-x-2 divide-[#21162B] text-xs">
                <div class="p-4 space-y-1.5 bg-[#B9A5FF]/35 dark:bg-[#8528E8]/20">
                  <span class="font-mono-data text-[9px] font-bold uppercase tracking-widest text-[#21162B] dark:text-[#B9A5FF] block">
                    Step 1 · What It Implies
                  </span>
                  <p class="text-[#21162B] dark:text-[#E4D4F7] leading-relaxed font-medium">
                    {{ claim.whatItImplies || 'Suggests a promotional or nutritional benefit to catch shopper attention.' }}
                  </p>
                </div>

                <div class="p-4 space-y-1.5 bg-[#54DCE0]/25 dark:bg-[#54DCE0]/15">
                  <span class="font-mono-data text-[9px] font-bold uppercase tracking-widest text-[#21162B] dark:text-[#54DCE0] block">
                    Step 2 · Evidence Required
                  </span>
                  <p class="text-[#21162B] dark:text-[#E4D4F7] leading-relaxed font-medium">
                    {{ claim.evidenceRequired || 'Verifiable ingredient proportions, baseline comparison, or nutrition facts on pack.' }}
                  </p>
                </div>

                <div class="p-4 space-y-1.5 bg-[#FFE58A] text-[#21162B]">
                  <span class="font-mono-data text-[9px] font-bold uppercase tracking-widest text-[#8528E8] block">
                    Step 3 · What This Label Shows
                  </span>
                  <p class="text-[#21162B] leading-relaxed font-bold">
                    {{ claim.reasoning }}
                  </p>
                </div>
              </div>
            </article>
          }
        </div>
      }
    </article>
  `,
})
export class ClaimInvestigationComponent {
  readonly claims = input.required<ClaimVerdict[]>();
  readonly note = input<string | null | undefined>(null);

  stampLabel(verdict: string): string {
    switch (verdict?.toUpperCase()) {
      case 'VERIFIED': return '✓ Verified';
      case 'MISLEADING': return '⚠ Misleading';
      case 'FALSE': return '✕ Contradicted';
      default: return '? Unverifiable';
    }
  }

  stampClass(verdict: string): string {
    switch (verdict?.toUpperCase()) {
      case 'VERIFIED': return 'bg-[#a7f3d0] text-[#21162B]';
      case 'MISLEADING': return 'bg-[#FF873D] text-[#21162B]';
      case 'FALSE': return 'bg-[#FF557C] text-[#21162B]';
      default: return 'bg-[#FFF5DC] text-[#21162B]';
    }
  }
}
