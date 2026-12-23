import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';
import {
  HiddenIngredientsGuide,
  IngredientEducationGuide,
  IngredientExplanation,
} from '../../../core/models/product.model';
import { LearningJourneyComponent } from './learning-journey.component';

@Component({
  selector: 'app-ingredient-ladder',
  standalone: true,
  imports: [LearningJourneyComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <article class="space-y-7">
      <!-- Chapter Masthead -->
      <header class="space-y-2 border-b-[3px] border-[#21162B] dark:border-[#FFE58A] pb-4">
        <span class="manga-box-sm bg-[#FFE58A] text-[#21162B] px-2.5 py-0.5 font-mono-data text-[10px] font-bold uppercase tracking-widest inline-block -rotate-1">
          02 — Ingredient Detective · From Most to Least
        </span>
        <h3 class="font-display text-4xl sm:text-5xl tracking-tight text-[#21162B] dark:text-[#FFF5DC] leading-none">
          THE INGREDIENT TRAIL
        </h3>
        <p class="font-editorial italic text-sm sm:text-base text-[#5C434B] dark:text-[#FFE58A]">
          Why the order of ingredients tells the real story before you even look at the nutrition table.
        </p>
      </header>

      <app-learning-journey
        lookingAt="Ingredients ordered by manufacture weight."
        labelShows="Exact sequence plus any declared percentages."
        meaning="The top three usually dominate the recipe."
        lesson="Order never reveals exact % unless printed on pack."
      />

      <!-- Golden Rule Callout (Electric Purple Pop Box) -->
      <aside class="manga-box bg-[#8528E8] text-[#FFF5DC] p-5 space-y-1.5">
        <span class="inline-block bg-[#FFE58A] text-[#21162B] border border-[#21162B] px-2 py-0.5 font-mono-data text-[9px] font-bold uppercase tracking-widest">
          Golden Rule · The Weight Hierarchy
        </span>
        <p class="font-masthead text-sm leading-relaxed font-semibold">
          {{ guide().orderingRuleExplanation }}
        </p>
      </aside>

      <!-- First-Three Spotlight -->
      @if (guide().firstThreeSpotlight) {
        <div class="border-y border-stone-300 dark:border-slate-700 py-4 flex items-start gap-4">
          <div class="font-editorial text-3xl font-bold text-stone-950 dark:text-amber-400 leading-none shrink-0 tabular-nums">
            1–3
          </div>
          <div class="space-y-1">
            <span class="broadsheet-kicker text-stone-500 dark:text-slate-400 block">
              Spotlight on the Lead Ingredients
            </span>
            <p class="text-sm text-stone-800 dark:text-slate-200 leading-relaxed">
              {{ guide().firstThreeSpotlight }}
            </p>
          </div>
        </div>
      }

      <!-- Connected Vertical Ingredient Trail -->
      @if (guide().items.length === 0) {
        <div class="border border-dashed border-stone-400 dark:border-slate-600 p-8 text-center text-xs text-stone-500 dark:text-slate-400">
          No ingredients were extracted from this scan yet. Upload the ingredients panel to inspect the weight trail.
        </div>
      } @else {
        <div class="space-y-3">
          <div class="flex flex-wrap items-center justify-between gap-2 pb-2 border-b border-stone-300 dark:border-slate-700">
            <span class="broadsheet-kicker text-stone-600 dark:text-slate-300">
              Heaviest at Top → Lightest at Bottom ({{ guide().items.length }} Declared Items)
            </span>
            <span class="font-mono-data text-[10px] text-stone-500 dark:text-slate-400">
              Select any item to expand annotation
            </span>
          </div>

          <div class="relative pl-5 sm:pl-6 space-y-0">
            <!-- Continuous vertical ink spine -->
            <div class="absolute left-[11px] sm:left-[13px] top-4 bottom-4 w-px bg-stone-400 dark:bg-slate-600" aria-hidden="true"></div>

            @for (item of guide().items; track item.position) {
              @let isOpen = expandedPos() === item.position;
              <div class="relative pb-3">
                <!-- Connected node marker -->
                <span
                  class="absolute -left-5 sm:-left-6 top-3 flex h-6 w-6 items-center justify-center font-mono-data text-[10px] font-bold border transition-colors"
                  [class]="item.position <= 3
                    ? 'bg-stone-950 text-white border-stone-950 dark:bg-amber-400 dark:text-slate-950 dark:border-amber-400'
                    : 'bg-white text-stone-700 border-stone-400 dark:bg-slate-900 dark:text-slate-300 dark:border-slate-600'"
                >
                  {{ item.position }}
                </span>

                <div
                  class="ml-3 border-b border-stone-200 dark:border-slate-800 transition-colors"
                  [class]="isOpen ? 'bg-stone-50 dark:bg-slate-800/60 border-l-2 border-l-stone-950 dark:border-l-amber-400' : ''"
                >
                  <button
                    type="button"
                    (click)="toggleItem(item.position)"
                    [attr.aria-expanded]="isOpen"
                    class="w-full text-left px-3 py-3 space-y-2 focus-visible:outline focus-visible:outline-2"
                  >
                    <div class="flex flex-wrap items-baseline justify-between gap-2">
                      <div class="flex flex-wrap items-center gap-2 min-w-0">
                        <span class="font-editorial text-lg font-bold text-stone-950 dark:text-slate-50 leading-tight">
                          {{ item.name }}
                        </span>
                        @if (item.declaredPercentage !== null && item.declaredPercentage !== undefined) {
                          <span class="font-mono-data text-[10px] font-bold px-1.5 py-0.5 border border-emerald-700 text-emerald-800 dark:border-emerald-400 dark:text-emerald-300">
                            {{ item.declaredPercentage }}% declared
                          </span>
                        }
                        @if (item.allergenFlag) {
                          <span class="font-mono-data text-[10px] font-bold uppercase px-1.5 py-0.5 border border-red-700 text-red-800 dark:border-rose-400 dark:text-rose-300">
                            Allergen: {{ item.allergenFlag }}
                          </span>
                        }
                        @if (item.hiddenSugar) {
                          <span class="font-mono-data text-[10px] font-bold uppercase px-1.5 py-0.5 border border-amber-700 text-amber-800 dark:border-amber-400 dark:text-amber-300">
                            Added Sugar
                          </span>
                        }
                      </div>

                      <span class="font-mono-data text-[10px] uppercase tracking-wider text-stone-500 dark:text-slate-400 shrink-0">
                        {{ item.category }} {{ isOpen ? '−' : '+' }}
                      </span>
                    </div>

                    <!-- Illustrative descending ink bar (never invented %) -->
                    <div class="h-1.5 w-full bg-stone-200 dark:bg-slate-800 overflow-hidden">
                      <div
                        class="h-full transition-all duration-300"
                        [class]="barColorClass(item)"
                        [style.width.%]="barWidthPercent(item)"
                      ></div>
                    </div>

                    <p class="text-xs text-stone-600 dark:text-slate-300 leading-snug">
                      {{ item.plainEnglishExplanation }}
                    </p>
                  </button>

                  @if (isOpen) {
                    <div class="px-3 pb-3.5 pt-2 grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs border-t border-stone-200 dark:border-slate-700/70">
                      <div>
                        <span class="broadsheet-kicker text-[9px] text-stone-500 dark:text-slate-400 block mb-0.5">
                          Why It's In This Recipe
                        </span>
                        <p class="text-stone-800 dark:text-slate-200 leading-relaxed">{{ item.typicalFunction }}</p>
                      </div>
                      <div>
                        <span class="broadsheet-kicker text-[9px] text-stone-500 dark:text-slate-400 block mb-0.5">
                          Nutritional Significance
                        </span>
                        <p class="text-stone-800 dark:text-slate-200 leading-relaxed">{{ item.nutritionalSignificance }}</p>
                      </div>
                      @if (item.limitations) {
                        <p class="sm:col-span-2 font-reading italic text-[12px] text-amber-800 dark:text-amber-300">
                          Annotation: {{ item.limitations }}
                        </p>
                      }
                    </div>
                  }
                </div>
              </div>
            }
          </div>

          <p class="font-mono-data text-[10px] text-stone-500 dark:text-slate-400 pt-2 border-t border-stone-300 dark:border-slate-700 leading-relaxed">
            NOTE: Bar lengths illustrate descending order only — they are NOT measured percentages unless tagged "declared". Actual percentages cannot be deduced from list order alone.
          </p>
        </div>
      }

      <!-- Category Grouping Matrix (Spot Split Sugars & Patterns) -->
      @if (hiddenIngredients() && hiddenIngredients()!.groups.length > 0) {
        <section class="pt-4 border-t-2 border-stone-950 dark:border-slate-600 space-y-4">
          <div class="space-y-1">
            <span class="broadsheet-kicker text-stone-500 dark:text-slate-400 block">
              Pattern Analysis · Grouping by Nutritional Role
            </span>
            <p class="text-sm text-stone-700 dark:text-slate-300 leading-relaxed">
              {{ hiddenIngredients()!.summary }}
            </p>
          </div>

          <div class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 border-t border-l border-stone-300 dark:border-slate-700">
            @for (group of hiddenIngredients()!.groups; track group.category) {
              <div
                class="p-4 border-r border-b border-stone-300 dark:border-slate-700 flex flex-col gap-2.5"
                [class]="group.category === 'SUGARS' ? 'bg-amber-50/50 dark:bg-amber-950/15' : 'bg-white dark:bg-slate-900/40'"
              >
                <div class="flex items-baseline justify-between gap-2">
                  <h4 class="font-editorial text-sm font-bold text-stone-950 dark:text-slate-100">
                    {{ group.label }}
                  </h4>
                  <span class="font-mono-data text-[10px] font-bold text-stone-500 dark:text-slate-400">
                    ×{{ group.items.length }}
                  </span>
                </div>
                <p class="text-[11px] text-stone-600 dark:text-slate-400 leading-relaxed">
                  {{ group.whyItMatters }}
                </p>
                <div class="flex flex-wrap gap-1.5 mt-auto pt-1">
                  @for (gItem of group.items; track gItem.name) {
                    <span
                      class="font-mono-data text-[10px] px-1.5 py-0.5 border"
                      [class]="gItem.addedSugar
                        ? 'border-amber-700 text-amber-900 dark:border-amber-400 dark:text-amber-300 font-semibold'
                        : 'border-stone-300 text-stone-700 dark:border-slate-600 dark:text-slate-200'"
                    >
                      {{ gItem.name }}
                    </span>
                  }
                </div>
              </div>
            }
          </div>
        </section>
      }
    </article>
  `,
})
export class IngredientLadderComponent {
  readonly guide = input.required<IngredientEducationGuide>();
  readonly hiddenIngredients = input<HiddenIngredientsGuide | null | undefined>(null);

  readonly expandedPos = signal<number | null>(1);
  readonly totalCount = computed(() => Math.max(this.guide().items.length, 1));

  toggleItem(position: number): void {
    this.expandedPos.update((curr) => (curr === position ? null : position));
  }

  barWidthPercent(item: IngredientExplanation): number {
    if (item.declaredPercentage !== null && item.declaredPercentage !== undefined && item.declaredPercentage > 0) {
      return Math.max(8, Math.min(100, item.declaredPercentage));
    }
    const n = this.totalCount();
    if (n === 1) return 100;
    const step = (100 - 20) / (n - 1);
    return Math.round(100 - (item.position - 1) * step);
  }

  barColorClass(item: IngredientExplanation): string {
    const cat = (item.category || '').toLowerCase();
    if (item.hiddenSugar || cat.includes('sugar')) return 'bg-amber-600 dark:bg-amber-400';
    if (cat.includes('fat') || cat.includes('oil')) return 'bg-red-700 dark:bg-rose-400';
    if (cat.includes('additive') || cat.includes('colour')) return 'bg-teal-700 dark:bg-teal-400';
    if (cat.includes('whole')) return 'bg-emerald-700 dark:bg-emerald-400';
    return 'bg-stone-800 dark:bg-slate-400';
  }
}
