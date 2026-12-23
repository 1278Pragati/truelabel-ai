import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { ScoreExplanationGuide, ShopperTakeawaysGuide } from '../../../core/models/product.model';
import { LearningJourneyComponent } from './learning-journey.component';

@Component({
  selector: 'app-score-and-takeaways',
  standalone: true,
  imports: [LearningJourneyComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <article class="space-y-8">
      <!-- Chapter Masthead -->
      <header class="space-y-1.5 border-b-[3px] border-[#21162B] dark:border-[#FFE58A] pb-4">
        <span class="manga-box-sm bg-[#54DCE0] text-[#21162B] px-2.5 py-0.5 font-mono-data text-[10px] font-bold uppercase tracking-widest inline-block -rotate-1">
          07 — The Final Verdict · Editorial Conclusion
        </span>
        <h3 class="font-display text-4xl sm:text-5xl tracking-tight text-[#21162B] dark:text-[#FFF5DC] leading-none">
          Score Math &amp; Shopper Takeaways
        </h3>
        <p class="font-editorial italic text-sm sm:text-base text-[#5C434B] dark:text-[#FFE58A]">
          Every bonus and penalty exposed, followed by calm practical lessons for your next grocery trip.
        </p>
      </header>

      <app-learning-journey
        lookingAt="Deterministic scoring formula and final conclusion."
        labelShows="Exact point deductions, bonuses, and confidence level."
        meaning="How sugar, fats, fibre, protein, and additives add up."
        lesson="Use this knowledge to compare products in the same aisle."
      />

      <!-- Score Masthead + Horizontal Diverging Waterfall -->
      @if (scoreGuide(); as sg) {
        <section class="manga-box bg-[#FFFDF5] dark:bg-[#191024] overflow-hidden grid grid-cols-1 lg:grid-cols-[240px_minmax(0,1fr)]">
          <div class="p-6 flex flex-col justify-between gap-3 border-b-2 lg:border-b-0 lg:border-r-2 border-[#21162B]" [class]="scorePosterClass(sg.score)">
            <span class="font-mono-data text-[10px] font-bold uppercase tracking-widest text-[#21162B]/80 block">
              Deterministic Score
            </span>
            <div class="flex items-baseline gap-1">
              <span class="font-display text-7xl text-[#21162B] tabular-nums leading-none drop-shadow-[3px_3px_0_rgba(255,245,220,0.85)]">
                {{ sg.score ?? '--' }}
              </span>
              <span class="font-mono-data text-sm font-bold text-[#21162B]/80">/100</span>
            </div>
            <div class="space-y-1.5">
              <span class="inline-block bg-[#21162B] text-[#FFE58A] px-2 py-0.5 font-mono-data text-[10px] font-bold uppercase tracking-wider">
                {{ sg.confidence }} confidence
              </span>
              <p class="font-mono-data text-[10px] font-bold text-[#21162B]/85 pt-2 border-t-2 border-dashed border-[#21162B]/30">
                Deterministic Score: {{ sg.score ?? '--' }} · AI estimate: {{ aiScore() ?? '--' }}
              </p>
            </div>
          </div>

          <div class="p-5 sm:p-6 space-y-4 min-w-0">
            <p class="font-masthead text-sm sm:text-base text-[#21162B] dark:text-[#FFF5DC] leading-relaxed">
              {{ sg.narrative }}
            </p>

            @if (sg.factors.length > 0) {
              <div class="space-y-2.5">
                @for (factor of sg.factors; track $index) {
                  <div class="space-y-1">
                    <div class="flex items-baseline justify-between gap-3 text-xs">
                      <span class="text-[#3F2B50] dark:text-[#E4D4F7] leading-snug" [class.font-bold]="factor.impact === 'BASELINE'">
                        {{ factor.detail }}
                      </span>
                      @if (factor.pointsDelta !== null && factor.pointsDelta !== undefined) {
                        <span
                          class="shrink-0 font-mono-data font-bold tabular-nums px-1.5 py-0.5 border border-[#21162B]"
                          [class]="factor.pointsDelta < 0 ? 'bg-[#FF557C] text-[#21162B]' : 'bg-[#a7f3d0] text-[#21162B]'"
                        >
                          {{ factor.pointsDelta > 0 ? '+' : '' }}{{ factor.pointsDelta }} pts
                        </span>
                      } @else if (factor.impact === 'BASELINE' && sg.baselinePoints !== null) {
                        <span class="shrink-0 font-mono-data font-bold bg-[#FFE58A] text-[#21162B] px-1.5 py-0.5 border border-[#21162B]">
                          {{ sg.baselinePoints }} pts
                        </span>
                      }
                    </div>
                    @if (factor.pointsDelta !== null && factor.pointsDelta !== undefined) {
                      <div class="h-2.5 w-full border border-[#21162B] bg-[#FFF5DC] dark:bg-[#261836] overflow-hidden">
                        <div
                          class="h-full"
                          [class]="factor.pointsDelta < 0 ? 'bg-[#FF557C]' : 'bg-[#10b981]'"
                          [style.width.%]="factorBarPct(factor.pointsDelta)"
                        ></div>
                      </div>
                    }
                  </div>
                }
              </div>
            }

            <p class="font-mono-data text-[10px] text-[#5C434B] dark:text-[#C9B7DE] pt-2 border-t-2 border-dashed border-[#21162B]/20 dark:border-[#FFF5DC]/20 leading-relaxed">
              {{ sg.methodologyNote }}
            </p>
          </div>
        </section>
      }

      <!-- Two-Column Pop-Zine Takeaways -->
      @if (takeaways(); as tk) {
        <section class="grid grid-cols-1 md:grid-cols-2 gap-5">
          @if (tk.mostImportantFindings.length > 0) {
            <div class="manga-box-sm bg-[#FFFDF5] dark:bg-[#191024] overflow-hidden">
              <span class="block bg-[#8528E8] text-[#FFF5DC] border-b-2 border-[#21162B] px-4 py-2 font-mono-data text-[10px] font-bold uppercase tracking-widest">
                Key Findings
              </span>
              <ul class="p-4 space-y-2 text-sm text-[#21162B] dark:text-[#E4D4F7]">
                @for (f of tk.mostImportantFindings; track f) {
                  <li class="flex items-start gap-2.5">
                    <span class="font-mono-data font-bold text-[#8528E8] dark:text-[#B9A5FF] shrink-0">→</span>
                    <span class="leading-relaxed">{{ f }}</span>
                  </li>
                }
              </ul>
            </div>
          }

          @if (tk.whatToCompareWhenShopping.length > 0) {
            <div class="manga-box-sm bg-[#FFFDF5] dark:bg-[#191024] overflow-hidden">
              <span class="block bg-[#54DCE0] text-[#21162B] border-b-2 border-[#21162B] px-4 py-2 font-mono-data text-[10px] font-bold uppercase tracking-widest">
                What to Compare Next Time
              </span>
              <ul class="p-4 space-y-2 text-sm text-[#21162B] dark:text-[#E4D4F7]">
                @for (c of tk.whatToCompareWhenShopping; track c) {
                  <li class="flex items-start gap-2.5">
                    <span class="font-mono-data font-bold text-[#0f766e] dark:text-[#54DCE0] shrink-0">✓</span>
                    <span class="leading-relaxed">{{ c }}</span>
                  </li>
                }
              </ul>
            </div>
          }

          @if (tk.whatToWatchOutFor.length > 0) {
            <div class="manga-box-sm bg-[#FFFDF5] dark:bg-[#191024] overflow-hidden">
              <span class="block bg-[#FF557C] text-[#21162B] border-b-2 border-[#21162B] px-4 py-2 font-mono-data text-[10px] font-bold uppercase tracking-widest">
                Points to Watch
              </span>
              <ul class="p-4 space-y-2 text-sm text-[#21162B] dark:text-[#E4D4F7]">
                @for (w of tk.whatToWatchOutFor; track w) {
                  <li class="flex items-start gap-2.5">
                    <span class="font-mono-data font-bold text-[#FF557C] shrink-0">!</span>
                    <span class="leading-relaxed">{{ w }}</span>
                  </li>
                }
              </ul>
            </div>
          }

          @if (tk.whatYouLearned.length > 0) {
            <div class="manga-box-sm bg-[#FFFDF5] dark:bg-[#191024] overflow-hidden">
              <span class="block bg-[#FFE58A] text-[#21162B] border-b-2 border-[#21162B] px-4 py-2 font-mono-data text-[10px] font-bold uppercase tracking-widest">
                Skills Learned From This Label
              </span>
              <ul class="p-4 space-y-2 text-sm text-[#21162B] dark:text-[#E4D4F7]">
                @for (l of tk.whatYouLearned; track l) {
                  <li class="flex items-start gap-2.5">
                    <span class="font-mono-data font-bold text-[#FF873D] shrink-0">★</span>
                    <span class="leading-relaxed">{{ l }}</span>
                  </li>
                }
              </ul>
            </div>
          }
        </section>

        @if (tk.claimsToVerifyFurther.length > 0) {
          <div class="manga-box-sm bg-[#FFE58A]/75 text-[#21162B] p-4 space-y-1.5">
            <span class="font-mono-data text-[10px] font-bold uppercase tracking-widest text-[#8528E8] block">
              Claims Worth Checking Further
            </span>
            <ul class="list-disc pl-4 space-y-1 text-xs font-medium text-[#21162B]">
              @for (cv of tk.claimsToVerifyFurther; track cv) {
                <li>{{ cv }}</li>
              }
            </ul>
          </div>
        }

        <!-- Editorial Pull-Quote Closing Verdict -->
        <blockquote class="manga-box-lg bg-[#21162B] text-[#FFF5DC] p-6 sm:p-8 space-y-2">
          <span class="font-mono-data text-[10px] font-bold uppercase tracking-[0.2em] text-[#FFE58A] block">
            The Bottom Line
          </span>
          <p class="font-editorial text-2xl sm:text-3xl italic text-[#FFF5DC] leading-snug">
            “{{ tk.finalAssessment }}”
          </p>
        </blockquote>
      }
    </article>
  `,
})
export class ScoreAndTakeawaysComponent {
  readonly scoreGuide = input<ScoreExplanationGuide | null | undefined>(null);
  readonly takeaways = input<ShopperTakeawaysGuide | null | undefined>(null);
  readonly aiScore = input<number | null | undefined>(null);

  scorePosterClass(score: number | null | undefined): string {
    if (score === null || score === undefined) return 'bg-[#B9A5FF]';
    if (score >= 70) return 'bg-[#a7f3d0]';
    if (score >= 40) return 'bg-[#FFE58A]';
    return 'bg-[#FF557C]';
  }

  factorBarPct(delta: number): number {
    return Math.max(6, Math.min(100, Math.round((Math.abs(delta) / 20) * 100)));
  }
}
