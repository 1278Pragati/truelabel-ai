import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';
import { NutrientExplanation, NutritionEducationGuide } from '../../../core/models/product.model';
import { LearningJourneyComponent } from './learning-journey.component';

type DisplayBasis = 'PER_100G' | 'PER_SERVING';

@Component({
  selector: 'app-nutrition-visuals',
  standalone: true,
  imports: [LearningJourneyComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <article class="space-y-7">
      <!-- Masthead + Basis Toggle -->
      <header class="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4 border-b-[3px] border-[#21162B] dark:border-[#FFE58A] pb-4">
        <div class="space-y-1.5">
          <span class="manga-box-sm bg-[#54DCE0] text-[#21162B] px-2.5 py-0.5 font-mono-data text-[10px] font-bold uppercase tracking-widest inline-block -rotate-1">
            03 — Nutrition Decoded · Data Desk
          </span>
          <h3 class="font-display text-4xl sm:text-5xl tracking-tight text-[#21162B] dark:text-[#FFF5DC] leading-none">
            WHAT THE NUMBERS MEAN
          </h3>
          <p class="font-editorial italic text-sm sm:text-base text-[#5C434B] dark:text-[#FFE58A]">
            Translating grams and milligrams into everyday portion intuition.
          </p>
        </div>

        <div class="inline-flex border-2 border-[#21162B] bg-[#FFF5DC] shadow-[3px_3px_0_#21162B] font-mono-data text-[11px] font-bold shrink-0" role="group" aria-label="Educational nutrition basis">
          <button
            type="button"
            (click)="mode.set('PER_100G')"
            class="px-3 py-1.5 transition-colors"
            [class]="mode() === 'PER_100G'
              ? 'bg-[#8528E8] text-[#FFF5DC]'
              : 'bg-transparent text-[#21162B] hover:bg-[#FFE58A]'"
          >
            PER 100{{ unitSuffix() }}
          </button>
          <button
            type="button"
            (click)="setPerServing()"
            [disabled]="!canShowServing()"
            [attr.title]="!canShowServing() ? 'Serving size is not declared on this label' : 'Switch to per declared serving'"
            class="px-3 py-1.5 transition-colors border-l-2 border-[#21162B] disabled:opacity-35 disabled:cursor-not-allowed"
            [class]="mode() === 'PER_SERVING'
              ? 'bg-[#8528E8] text-[#FFF5DC]'
              : 'bg-transparent text-[#21162B] hover:bg-[#FFE58A]'"
          >
            PER SERVING{{ guide().servingSizeDeclared ? ' (' + guide().servingSizeDeclared + ')' : '' }}
          </button>
        </div>
      </header>

      <app-learning-journey
        lookingAt="Normalized nutrient figures and daily reference limits."
        labelShows="Exact declared values for energy, fats, sugars, fibre, protein, sodium."
        meaning="Percentages compare against a general adult 2,000 kcal reference."
        lesson="Use per-100g/ml to compare rival brands fairly."
      />

      <p class="font-masthead text-sm sm:text-base text-[#3F2B50] dark:text-[#E4D4F7] leading-relaxed">
        {{ guide().overview }}
      </p>

      @if (guide().servingLimitationNote) {
        <p class="manga-box-sm bg-[#FFE58A] text-[#21162B] px-3.5 py-2 font-mono-data text-[11px] font-bold">
          {{ guide().servingLimitationNote }}
        </p>
      }

      <!-- Newspaper-Ruled Big-Typography Benchmark Strip -->
      @if (highlightTiles().length > 0) {
        <div class="space-y-2.5">
          <div class="flex flex-wrap items-center justify-between gap-2 font-mono-data text-[10px] font-bold uppercase tracking-wider text-[#5C434B] dark:text-[#C9B7DE]">
            <span>Reference Strip · {{ basisLabel() }}</span>
            <span>General adult reference (~2,000 kcal · WHO / ICMR-NIN / Codex)</span>
          </div>
          <div class="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-2.5">
            @for (tile of highlightTiles(); track tile.key) {
              <div class="manga-box-sm bg-[#FFFDF5] dark:bg-[#191024] p-3 space-y-2 flex flex-col justify-between sticker-pop">
                <div class="flex items-center justify-between gap-1">
                  <span class="font-mono-data text-[9px] font-bold uppercase tracking-wider text-[#21162B] dark:text-[#FFF5DC]">{{ tile.shortLabel }}</span>
                  <span class="h-2.5 w-2.5 border border-[#21162B]" [class]="tile.dotClass"></span>
                </div>
                <div>
                  <span class="font-display text-3xl text-[#21162B] dark:text-[#FFE58A] tabular-nums leading-none">
                    {{ tile.val }}
                  </span>
                  <span class="font-mono-data text-[10px] text-[#6C567C] dark:text-[#C9B7DE] ml-0.5">{{ tile.unit }}</span>
                </div>
                <div class="space-y-1">
                  <div class="h-2 w-full border border-[#21162B] bg-[#FFF5DC] dark:bg-[#261836]">
                    <div class="h-full" [class]="tile.barClass" [style.width.%]="clampPercent(tile.pct)"></div>
                  </div>
                  <span class="block font-mono-data text-[10px] font-bold text-[#3F2B50] dark:text-[#E4D4F7]">
                    {{ tile.pct !== null ? tile.pct + '% of ref.' : 'No ref.' }}
                  </span>
                </div>
              </div>
            }
          </div>
        </div>
      }

      <!-- Two-Column Graphic Feature: Sugar Teaspoons + Fat Breakdown -->
      <div class="grid grid-cols-1 lg:grid-cols-2 gap-6 items-start pt-2">
        <!-- Sugar Spoon Visual (Pop Infographic Callout - always dark ink on butter yellow!) -->
        <div class="manga-box bg-[#FFE58A] text-[#21162B] p-5 space-y-4">
          <div class="space-y-0.5">
            <span class="font-mono-data text-[10px] font-bold uppercase tracking-widest text-[#8528E8] block">
              Sugar Reality Check · {{ basisLabel() }}
            </span>
            <h4 class="font-display text-3xl tracking-wide text-[#21162B] leading-none">
              How Many Teaspoons Is That?
            </h4>
          </div>

          @if (activeSugarTeaspoons() !== null) {
            <div class="flex items-center gap-5">
              <svg class="h-16 w-16 shrink-0 text-[#21162B]" viewBox="0 0 64 64" fill="none" aria-hidden="true">
                <ellipse cx="22" cy="22" rx="14" ry="10" transform="rotate(-35 22 22)" fill="#FF873D" stroke="#21162B" stroke-width="2.5" />
                <path d="M31 31L54 54" stroke="#21162B" stroke-width="4" stroke-linecap="round" />
                <circle cx="19" cy="20" r="2" fill="#FFF5DC" />
                <circle cx="24" cy="18" r="1.5" fill="#FFF5DC" />
                <circle cx="23" cy="23" r="1.5" fill="#FFF5DC" />
              </svg>
              <div>
                <div class="flex items-baseline gap-2">
                  <span class="font-display text-6xl text-[#21162B] tabular-nums leading-none">
                    ~{{ activeSugarTeaspoons() }}
                  </span>
                  <span class="font-editorial italic text-xl font-bold text-[#8528E8]">teaspoons</span>
                </div>
                <p class="font-mono-data text-xs font-bold text-[#21162B]/80 mt-1">
                  {{ activeValue(totalSugarNutrient()) }} g total sugars · 4g ≈ 1 level tsp
                </p>
              </div>
            </div>

            <div class="flex flex-wrap gap-1.5" aria-hidden="true">
              @for (idx of sugarDotIndices(); track idx) {
                <span class="h-3 w-3 bg-[#FF557C] border border-[#21162B]"></span>
              }
              @if (hasMoreSugarDots()) {
                <span class="font-mono-data text-[10px] font-bold text-[#21162B] ml-1">+{{ extraSugarCount() }} more</span>
              }
            </div>

            <div class="space-y-1.5 pt-3 border-t-2 border-dashed border-[#21162B]/30">
              <div class="flex justify-between font-mono-data text-[11px] font-bold">
                <span class="text-[#21162B]">vs. WHO 50 g/day free-sugar cap*</span>
                <span class="bg-[#21162B] text-[#FFE58A] px-1.5 py-0.5">{{ activeSugarPctWho() }}%</span>
              </div>
              <div class="h-3 w-full border-2 border-[#21162B] bg-[#FFF5DC] overflow-hidden">
                <div
                  class="h-full transition-all duration-300"
                  [class]="(activeSugarPctWho() ?? 0) > 100 ? 'bg-[#FF557C]' : (activeSugarPctWho() ?? 0) > 50 ? 'bg-[#FF873D]' : 'bg-[#54DCE0]'"
                  [style.width.%]="clampPercent(activeSugarPctWho())"
                ></div>
              </div>
              <p class="text-[11px] text-[#21162B]/80 font-medium leading-snug">
                *WHO's 50 g cap (ideal &lt;25 g) applies to free/added sugars, not intrinsic sugars inside intact milk or whole fruit.
              </p>
            </div>
          } @else {
            <p class="font-mono-data text-xs font-bold text-[#21162B]/75">Total sugars not declared on this scan.</p>
          }
        </div>

        <!-- Fat Breakdown -->
        <div class="manga-box bg-[#FFFDF5] dark:bg-[#191024] p-5 space-y-4">
          <div class="space-y-0.5">
            <span class="font-mono-data text-[10px] font-bold uppercase tracking-widest text-[#FF873D] block">
              Fat Breakdown · {{ basisLabel() }}
            </span>
            <h4 class="font-display text-3xl tracking-wide text-[#21162B] dark:text-[#FFF5DC] leading-none">
              Quality Matters Beyond Total Fat
            </h4>
          </div>

          <div class="space-y-4">
            @for (fat of fatBars(); track fat.label) {
              <div class="space-y-1.5">
                <div class="flex items-baseline justify-between gap-2 text-xs">
                  <span class="font-extrabold uppercase tracking-wide text-[#21162B] dark:text-[#FFF5DC]">{{ fat.label }}</span>
                  <span class="font-mono-data font-bold" [class]="fat.textClass">
                    {{ fat.displayVal }}
                    @if (fat.pct !== null) {
                      <span class="font-normal text-[10px] text-[#5C434B] dark:text-[#C9B7DE]"> ({{ fat.pct }}% ref.)</span>
                    }
                  </span>
                </div>
                <div class="h-3 w-full border-2 border-[#21162B] bg-[#FFF5DC] dark:bg-[#261836]">
                  <div class="h-full transition-all duration-300" [class]="fat.barClass" [style.width.%]="clampPercent(fat.barPct)"></div>
                </div>
                <p class="text-[11px] text-[#5C434B] dark:text-[#C9B7DE]">{{ fat.note }}</p>
              </div>
            }
          </div>
        </div>
      </div>

      <!-- Non-Double-Counted Composition Graphic -->
      @if (compositionSegments().length > 0) {
        <section class="border-y-[3px] border-[#21162B] dark:border-[#FFE58A] py-5 space-y-3">
          <div class="flex flex-wrap items-baseline justify-between gap-2">
            <h4 class="font-display text-2xl tracking-wide text-[#21162B] dark:text-[#FFF5DC]">
              Macronutrient Composition ({{ basisLabel() }})
            </h4>
            <span class="font-mono-data text-[10px] font-bold uppercase tracking-wider text-[#8528E8] dark:text-[#B9A5FF]">
              Sugars shown inside carbs (no double-counting)
            </span>
          </div>

          <div class="flex h-10 w-full border-2 border-[#21162B] shadow-[3px_3px_0_#21162B] bg-[#FFF5DC] overflow-hidden" role="img" aria-label="Macronutrient composition bar">
            @for (seg of compositionSegments(); track seg.label) {
              <div
                class="h-full flex items-center justify-center font-mono-data text-[11px] font-bold text-white overflow-hidden whitespace-nowrap border-r border-[#21162B] last:border-r-0"
                [class]="seg.colorClass"
                [style.width.%]="seg.widthPct"
                [title]="seg.label + ': ' + seg.grams + ' g'"
              >
                @if (seg.widthPct >= 14) {
                  <span>{{ seg.grams }}g</span>
                }
              </div>
            }
          </div>

          <div class="flex flex-wrap gap-x-5 gap-y-1.5 font-mono-data text-[11px] font-bold text-[#21162B] dark:text-[#E4D4F7]">
            @for (seg of compositionSegments(); track seg.label) {
              <span class="inline-flex items-center gap-1.5">
                <span class="h-3 w-3 shrink-0 border border-[#21162B]" [class]="seg.colorClass"></span>
                <span>{{ seg.label }}: <span class="font-normal">{{ seg.grams }} g</span></span>
              </span>
            }
          </div>
          <p class="text-[11px] text-[#5C434B] dark:text-[#C9B7DE]">
            Mutually exclusive declared grams plotted against {{ mode() === 'PER_SERVING' && canShowServing() ? 'serving weight' : '100' + unitSuffix() }}. Remaining weight is typically moisture, ash, minerals, or undeclared components.
          </p>
        </section>
      }

      <!-- Ruled 10-Nutrient Reference Table -->
      <section class="space-y-2.5">
        <div class="flex items-center justify-between">
          <span class="manga-box-sm bg-[#21162B] text-[#FFE58A] px-2.5 py-0.5 font-mono-data text-[10px] font-bold uppercase tracking-widest inline-block">
            Full Nutrient Ledger · Tap Any Row for Explanation
          </span>
        </div>

        <div class="manga-box bg-[#FFFDF5] dark:bg-[#191024] divide-y-2 divide-[#21162B]/15 dark:divide-[#FFF5DC]/15 overflow-hidden">
          @for (n of guide().nutrients; track n.key) {
            @let isOpen = expandedNutrient() === n.key;
            <div>
              <button
                type="button"
                (click)="toggleNutrient(n.key)"
                [attr.aria-expanded]="isOpen"
                class="w-full px-3 sm:px-4 py-3 text-left flex items-center justify-between gap-3 hover:bg-[#FFE58A]/35 dark:hover:bg-[#8528E8]/20 transition-colors"
              >
                <div class="flex items-center gap-2.5 min-w-0">
                  <span class="h-2.5 w-2.5 border border-[#21162B] shrink-0" [class]="bandDotClass(n.band)"></span>
                  <span class="font-masthead text-sm font-bold text-[#21162B] dark:text-[#FFF5DC] truncate">{{ n.label }}</span>
                </div>
                <div class="flex items-center gap-3 shrink-0 font-mono-data">
                  <span class="text-xs sm:text-sm font-bold text-[#21162B] dark:text-[#FFE58A]">{{ formatActive(n) }}</span>
                  <span class="text-[9px] font-bold uppercase tracking-wider px-1.5 py-0.5 border-2 hidden sm:inline" [class]="bandStampClass(n.band)">
                    {{ n.band === 'INFO' ? 'Info' : n.band === 'MISSING' ? 'N/A' : n.band }}
                  </span>
                  <span class="inline-flex h-5 w-5 items-center justify-center border border-[#21162B] bg-[#FFF5DC] text-[#21162B] text-xs font-bold">{{ isOpen ? '−' : '+' }}</span>
                </div>
              </button>

              @if (isOpen) {
                <div class="px-4 pb-4 pt-3 bg-[#FFF5DC]/75 dark:bg-[#261836] grid grid-cols-1 md:grid-cols-3 gap-4 text-xs border-t-2 border-dashed border-[#21162B]/25 dark:border-[#FFF5DC]/20">
                  <div>
                    <span class="font-mono-data text-[9px] font-bold uppercase tracking-widest text-[#8528E8] dark:text-[#B9A5FF] block mb-0.5">What It Means</span>
                    <p class="text-[#3F2B50] dark:text-[#E4D4F7] leading-relaxed">{{ n.whatItMeans }}</p>
                  </div>
                  <div>
                    <span class="font-mono-data text-[9px] font-bold uppercase tracking-widest text-[#FF557C] block mb-0.5">Why It Matters</span>
                    <p class="text-[#3F2B50] dark:text-[#E4D4F7] leading-relaxed">{{ n.whyItMatters }}</p>
                  </div>
                  <div>
                    <span class="font-mono-data text-[9px] font-bold uppercase tracking-widest text-[#21162B] dark:text-[#FFE58A] block mb-0.5">In This Product</span>
                    <p class="font-semibold text-[#21162B] dark:text-[#FFF5DC] leading-relaxed">{{ n.productInterpretation }}</p>
                    @if (n.benchmarkLabel && n.benchmarkSource) {
                      <p class="font-mono-data text-[10px] text-[#5C434B] dark:text-[#C9B7DE] mt-1">
                        Ref: {{ n.benchmarkLabel }} ({{ n.benchmarkSource }})
                      </p>
                    }
                  </div>
                </div>
              }
            </div>
          }
        </div>
      </section>
    </article>
  `,
})
export class NutritionVisualsComponent {
  readonly guide = input.required<NutritionEducationGuide>();

  readonly mode = signal<DisplayBasis>('PER_100G');
  readonly expandedNutrient = signal<string | null>('totalSugars');

  readonly unitSuffix = computed(() => (this.guide().isLiquid ? 'ml' : 'g'));
  readonly canShowServing = computed(() => {
    const grams = this.guide().servingSizeGrams;
    return grams !== null && grams !== undefined && grams > 0;
  });

  readonly basisLabel = computed(() =>
    this.mode() === 'PER_SERVING' && this.canShowServing()
      ? `Per Serving (${this.guide().servingSizeDeclared})`
      : `Per 100${this.unitSuffix()}`,
  );

  readonly nutrientByKey = computed(() => {
    const map = new Map<string, NutrientExplanation>();
    for (const n of this.guide().nutrients) {
      map.set(n.key, n);
    }
    return map;
  });

  readonly totalSugarNutrient = computed(() => this.nutrientByKey().get('totalSugars') ?? null);

  readonly activeSugarTeaspoons = computed(() => {
    const g = this.guide();
    return this.mode() === 'PER_SERVING' && this.canShowServing()
      ? (g.sugarTeaspoonsPerServing ?? null)
      : (g.sugarTeaspoonsPer100g ?? null);
  });

  readonly activeSugarPctWho = computed(() => {
    const n = this.totalSugarNutrient();
    if (!n) return null;
    return this.mode() === 'PER_SERVING' && this.canShowServing()
      ? (n.percentOfBenchmarkPerServing ?? null)
      : (n.percentOfBenchmarkPer100g ?? null);
  });

  readonly sugarDotIndices = computed(() => {
    const count = Math.max(0, Math.min(20, Math.round(this.activeSugarTeaspoons() ?? 0)));
    return Array.from({ length: count }, (_, i) => i);
  });
  readonly hasMoreSugarDots = computed(() => Math.round(this.activeSugarTeaspoons() ?? 0) > 20);
  readonly extraSugarCount = computed(() => Math.max(0, Math.round(this.activeSugarTeaspoons() ?? 0) - 20));

  readonly highlightTiles = computed(() => {
    const specs = [
      { key: 'energy', shortLabel: 'Energy', barClass: 'bg-stone-900 dark:bg-slate-300', dotClass: 'bg-stone-800 dark:bg-slate-300' },
      { key: 'totalFat', shortLabel: 'Fat', barClass: 'bg-amber-600 dark:bg-amber-400', dotClass: 'bg-amber-600 dark:bg-amber-400' },
      { key: 'saturatedFat', shortLabel: 'Sat. Fat', barClass: 'bg-red-700 dark:bg-rose-400', dotClass: 'bg-red-700 dark:bg-rose-400' },
      { key: 'totalSugars', shortLabel: 'Sugars', barClass: 'bg-amber-600 dark:bg-amber-400', dotClass: 'bg-amber-600 dark:bg-amber-400' },
      { key: 'protein', shortLabel: 'Protein', barClass: 'bg-emerald-700 dark:bg-emerald-400', dotClass: 'bg-emerald-700 dark:bg-emerald-400' },
      { key: 'sodium', shortLabel: 'Sodium', barClass: 'bg-sky-700 dark:bg-sky-400', dotClass: 'bg-sky-700 dark:bg-sky-400' },
    ];
    const map = this.nutrientByKey();
    return specs
      .map((spec) => {
        const n = map.get(spec.key);
        if (!n) return null;
        const val = this.activeValue(n);
        const pct = this.mode() === 'PER_SERVING' && this.canShowServing()
          ? (n.percentOfBenchmarkPerServing ?? null)
          : (n.percentOfBenchmarkPer100g ?? null);
        return {
          ...spec,
          val: val !== null ? `${val}` : 'N/A',
          unit: n.unit,
          pct,
        };
      })
      .filter((t): t is NonNullable<typeof t> => t !== null);
  });

  readonly fatBars = computed(() => {
    const map = this.nutrientByKey();
    const total = map.get('totalFat');
    const sat = map.get('saturatedFat');
    const trans = map.get('transFat');

    const totalVal = this.activeValue(total ?? null);
    const satVal = this.activeValue(sat ?? null);
    const transVal = this.activeValue(trans ?? null);
    const maxFat = Math.max(totalVal ?? 0, 20);

    return [
      {
        label: 'Total Fat',
        displayVal: totalVal !== null ? `${totalVal} g` : 'Not declared',
        pct: this.activePct(total ?? null),
        barPct: totalVal !== null ? (totalVal / maxFat) * 100 : 0,
        barClass: 'bg-stone-800 dark:bg-slate-300',
        textClass: 'text-stone-900 dark:text-slate-100',
        note: 'All fat types combined (saturated + unsaturated + trans).',
      },
      {
        label: 'Saturated Fat',
        displayVal: satVal !== null ? `${satVal} g` : 'Not declared',
        pct: this.activePct(sat ?? null),
        barPct: satVal !== null ? (satVal / maxFat) * 100 : 0,
        barClass: 'bg-amber-600 dark:bg-amber-400',
        textClass: 'text-amber-800 dark:text-amber-300',
        note: 'WHO / ICMR-NIN general guidance: <10% of daily calories (~20 g/day).',
      },
      {
        label: 'Trans Fat',
        displayVal: transVal !== null ? `${transVal} g` : 'Not declared',
        pct: this.activePct(trans ?? null),
        barPct: transVal !== null ? Math.min(100, (transVal / 2.0) * 100) : 0,
        barClass: (transVal ?? 0) > 0 ? 'bg-red-700 dark:bg-rose-400' : 'bg-emerald-700 dark:bg-emerald-400',
        textClass: (transVal ?? 0) > 0 ? 'text-red-800 dark:text-rose-300' : 'text-emerald-800 dark:text-emerald-300',
        note: 'Keep industrial trans fat as low as possible (<2 g/day upper cap).',
      },
    ];
  });

  readonly compositionSegments = computed(() => {
    const map = this.nutrientByKey();
    const totalFat = this.activeValue(map.get('totalFat') ?? null) ?? 0;
    const carbs = this.activeValue(map.get('carbohydrates') ?? null) ?? 0;
    const sugars = this.activeValue(map.get('totalSugars') ?? null) ?? 0;
    const protein = this.activeValue(map.get('protein') ?? null) ?? 0;
    const fibre = this.activeValue(map.get('fibre') ?? null) ?? 0;

    const effectiveSugars = Math.min(sugars, carbs > 0 ? carbs : sugars);
    const otherCarbs = Math.max(0, Math.round((carbs - effectiveSugars) * 10) / 10);

    const basisTotal = this.mode() === 'PER_SERVING' && this.canShowServing()
      ? Math.max(this.guide().servingSizeGrams ?? 0, effectiveSugars + otherCarbs + totalFat + protein)
      : Math.max(100, effectiveSugars + otherCarbs + totalFat + protein);

    if (basisTotal <= 0 || effectiveSugars + otherCarbs + totalFat + protein <= 0) {
      return [];
    }

    const segments: { label: string; grams: number; widthPct: number; colorClass: string }[] = [];
    if (effectiveSugars > 0) {
      segments.push({ label: 'Sugars', grams: round1(effectiveSugars), widthPct: (effectiveSugars / basisTotal) * 100, colorClass: 'bg-amber-600' });
    }
    if (otherCarbs > 0) {
      segments.push({ label: 'Other Carbs', grams: round1(otherCarbs), widthPct: (otherCarbs / basisTotal) * 100, colorClass: 'bg-stone-600 dark:bg-slate-500' });
    }
    if (totalFat > 0) {
      segments.push({ label: 'Total Fat', grams: round1(totalFat), widthPct: (totalFat / basisTotal) * 100, colorClass: 'bg-red-700' });
    }
    if (protein > 0) {
      segments.push({ label: 'Protein', grams: round1(protein), widthPct: (protein / basisTotal) * 100, colorClass: 'bg-emerald-700' });
    }
    if (fibre > 0 && carbs === 0) {
      segments.push({ label: 'Fibre', grams: round1(fibre), widthPct: (fibre / basisTotal) * 100, colorClass: 'bg-teal-700' });
    }
    return segments;
  });

  setPerServing(): void {
    if (this.canShowServing()) this.mode.set('PER_SERVING');
  }

  toggleNutrient(key: string): void {
    this.expandedNutrient.update((curr) => (curr === key ? null : key));
  }

  activeValue(n: NutrientExplanation | null): number | null {
    if (!n) return null;
    return this.mode() === 'PER_SERVING' && this.canShowServing()
      ? (n.valuePerServing ?? null)
      : (n.valuePer100g ?? null);
  }

  activePct(n: NutrientExplanation | null): number | null {
    if (!n) return null;
    return this.mode() === 'PER_SERVING' && this.canShowServing()
      ? (n.percentOfBenchmarkPerServing ?? null)
      : (n.percentOfBenchmarkPer100g ?? null);
  }

  formatActive(n: NutrientExplanation): string {
    const val = this.activeValue(n);
    return val === null ? 'Not declared' : `${val} ${n.unit}`;
  }

  clampPercent(pct: number | null): number {
    if (pct === null || !Number.isFinite(pct)) return 0;
    return Math.max(0, Math.min(100, pct));
  }

  bandDotClass(band: string): string {
    switch (band) {
      case 'HIGH': return 'bg-red-700 dark:bg-rose-400';
      case 'MODERATE': return 'bg-amber-600 dark:bg-amber-400';
      case 'LOW': return 'bg-emerald-700 dark:bg-emerald-400';
      case 'MISSING': return 'bg-stone-400';
      default: return 'bg-stone-700 dark:bg-slate-400';
    }
  }

  bandStampClass(band: string): string {
    switch (band) {
      case 'HIGH': return 'border-red-700 text-red-800 dark:border-rose-400 dark:text-rose-300';
      case 'MODERATE': return 'border-amber-700 text-amber-800 dark:border-amber-400 dark:text-amber-300';
      case 'LOW': return 'border-emerald-700 text-emerald-800 dark:border-emerald-400 dark:text-emerald-300';
      default: return 'border-stone-400 text-stone-600 dark:border-slate-600 dark:text-slate-300';
    }
  }
}

function round1(val: number): number {
  return Math.round(val * 10) / 10;
}
