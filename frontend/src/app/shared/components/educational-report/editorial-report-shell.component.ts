import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  computed,
  input,
  signal,
  viewChild,
} from '@angular/core';
import { AiReportResponse } from '../../../core/models/product.model';
import { ReportOverviewComponent } from './report-overview.component';
import { IngredientLadderComponent } from './ingredient-ladder.component';
import { NutritionVisualsComponent } from './nutrition-visuals.component';
import { AdditiveDecoderComponent } from './additive-decoder.component';
import { ClaimInvestigationComponent } from './claim-investigation.component';
import { NovaSpectrumComponent } from './nova-spectrum.component';
import { ScoreAndTakeawaysComponent } from './score-and-takeaways.component';

export type ChapterId =
  | 'overview'
  | 'ingredients'
  | 'nutrition'
  | 'additives'
  | 'claims'
  | 'processing'
  | 'verdict';

interface ChapterDef {
  id: ChapterId;
  num: string;
  title: string;
  shortTitle: string;
  highlightTone: 'CRIMSON' | 'AMBER' | 'EMERALD' | 'NEUTRAL';
  highlightHint?: string;
}

@Component({
  selector: 'app-editorial-report-shell',
  standalone: true,
  imports: [
    ReportOverviewComponent,
    IngredientLadderComponent,
    NutritionVisualsComponent,
    AdditiveDecoderComponent,
    ClaimInvestigationComponent,
    NovaSpectrumComponent,
    ScoreAndTakeawaysComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div #reportTop class="scroll-mt-20 space-y-5">
      <!-- Mobile Horizontal Chapter Navigation Strip -->
      <nav
        aria-label="Report chapters"
        class="lg:hidden -mx-5 px-5 sm:-mx-7 sm:px-7 border-y border-stone-300 dark:border-slate-700/90 bg-stone-50/90 dark:bg-slate-900/95 overflow-x-auto"
      >
        <div class="flex items-stretch gap-1 min-w-max py-1">
          @for (ch of chapters(); track ch.id) {
            <button
              type="button"
              (click)="selectChapter(ch.id, false)"
              class="relative px-3 py-2.5 text-left transition-colors whitespace-nowrap border-b-2 focus-visible:outline focus-visible:outline-2"
              [class]="activeChapterId() === ch.id
                ? 'border-stone-950 dark:border-amber-400 text-stone-950 dark:text-amber-300 font-bold'
                : 'border-transparent text-stone-500 dark:text-slate-400 hover:text-stone-900 dark:hover:text-slate-200'"
            >
              <span class="font-mono-data text-[10px] tracking-wider mr-1 opacity-75">{{ ch.num }}</span>
              <span class="text-xs">{{ ch.shortTitle }}</span>
              @if (ch.highlightTone !== 'NEUTRAL') {
                <span class="ml-1.5 inline-block h-1.5 w-1.5 rounded-full align-middle" [class]="dotClass(ch.highlightTone)"></span>
              }
            </button>
          }
        </div>
      </nav>

      <!-- Desktop Split Broadsheet Layout: Persistent Left Rail + Dedicated Chapter Stage -->
      <div class="grid grid-cols-1 lg:grid-cols-[248px_minmax(0,1fr)] gap-6 lg:gap-10 items-start">
        <!-- Left-Side Persistent Editorial Rail (Desktop) -->
        <aside class="hidden lg:block sticky top-20 space-y-5 pr-6 border-r border-stone-300 dark:border-slate-700/80">
          <!-- Edition Context Box -->
          <div class="pb-4 border-b border-stone-300 dark:border-slate-700/80 space-y-2">
            <span class="broadsheet-kicker text-stone-500 dark:text-slate-400 block">
              Label Edition
            </span>
            <p class="font-editorial text-lg font-bold text-stone-950 dark:text-slate-50 leading-tight">
              {{ productName() }}
            </p>
            <div class="flex items-center gap-3 pt-1 font-mono-data text-[11px]">
              <span class="font-bold" [class]="scoreTextClass()">
                SCORE {{ detScore()?.score ?? report().healthScore ?? '--' }}/100
              </span>
              <span class="text-stone-400 dark:text-slate-600">|</span>
              <span class="font-bold text-stone-700 dark:text-slate-200">
                NOVA {{ report().novaClass ?? '--' }}
              </span>
            </div>
          </div>

          <!-- Reading Progress Indicator -->
          <div class="space-y-1.5">
            <div class="flex items-center justify-between font-mono-data text-[10px] uppercase tracking-wider text-stone-500 dark:text-slate-400">
              <span>Reading Progress</span>
              <span>{{ activeIndex() + 1 }} / {{ chapters().length }}</span>
            </div>
            <div class="h-3 w-full border-2 border-[#21162B] bg-[#FFF5DC] overflow-hidden">
              <div
                class="h-full bg-[#8528E8] transition-all duration-300"
                [style.width.%]="progressPercent()"
              ></div>
            </div>
          </div>

          <!-- 7 Chapter Index -->
          <nav aria-label="Report chapters sidebar" class="space-y-0.5">
            @for (ch of chapters(); track ch.id) {
              <button
                type="button"
                (click)="selectChapter(ch.id, true)"
                class="w-full text-left py-2.5 px-2 border-l-2 transition-colors flex items-start gap-2.5 focus-visible:outline focus-visible:outline-2"
                [class]="activeChapterId() === ch.id
                  ? 'border-[#21162B] bg-[#FFE58A] text-[#21162B] shadow-[3px_3px_0_#21162B]'
                  : 'border-transparent text-[#3F2B50] dark:text-[#E4D4F7] hover:bg-[#FFE58A]/40 hover:text-[#21162B]'"
              >
                <span
                  class="font-editorial text-base font-bold leading-none mt-0.5 shrink-0 tabular-nums"
                  [class]="activeChapterId() === ch.id ? 'text-stone-950 dark:text-amber-400' : 'text-stone-400 dark:text-slate-600'"
                >
                  {{ ch.num }}
                </span>
                <div class="min-w-0 flex-1">
                  <span class="block text-xs font-bold uppercase tracking-wider leading-tight">
                    {{ ch.title }}
                  </span>
                  @if (ch.highlightHint) {
                    <span class="mt-0.5 inline-flex items-center gap-1.5 font-mono-data text-[9px] text-stone-500 dark:text-slate-400">
                      @if (ch.highlightTone !== 'NEUTRAL') {
                        <span class="h-1.5 w-1.5 rounded-full shrink-0" [class]="dotClass(ch.highlightTone)"></span>
                      }
                      <span class="truncate">{{ ch.highlightHint }}</span>
                    </span>
                  }
                </div>
              </button>
            }
          </nav>

          <!-- Supplementary Q&A Anchor -->
          <div class="pt-4 border-t border-stone-300 dark:border-slate-700/80">
            <a
              href="#ask-truelabel-desk"
              class="block text-xs font-medium text-stone-600 dark:text-slate-400 hover:text-stone-950 dark:hover:text-amber-300 transition-colors"
            >
              <span class="broadsheet-kicker block text-[9px] text-stone-400 dark:text-slate-500 mb-0.5">
                After Reading
              </span>
              Ask TrueLabel AI Desk ↓
            </a>
          </div>
        </aside>

        <!-- Dedicated Single-Chapter Stage -->
        <div class="min-w-0 space-y-8">
          <div class="chapter-stage-enter" [attr.data-chapter]="activeChapterId()">
            @switch (activeChapterId()) {
              @case ('overview') {
                @if (edu().overview) {
                  <app-report-overview
                    [overview]="edu().overview!"
                    [score]="detScore()?.score ?? report().healthScore"
                    [aiScore]="report().healthScore"
                    [confidence]="detScore()?.confidence"
                    [novaClass]="report().novaClass"
                    (jumpToChapter)="selectChapter($event, true)"
                  />
                }
              }
              @case ('ingredients') {
                @if (edu().ingredientGuide) {
                  <app-ingredient-ladder
                    [guide]="edu().ingredientGuide!"
                    [hiddenIngredients]="edu().hiddenIngredients"
                  />
                }
              }
              @case ('nutrition') {
                @if (edu().nutritionGuide) {
                  <app-nutrition-visuals [guide]="edu().nutritionGuide!" />
                }
              }
              @case ('additives') {
                @if (edu().additiveGuide) {
                  <app-additive-decoder [guide]="edu().additiveGuide!" />
                }
              }
              @case ('claims') {
                <app-claim-investigation
                  [claims]="report().claimVerdicts"
                  [note]="edu().claimInvestigationNote"
                />
              }
              @case ('processing') {
                @if (edu().novaGuide) {
                  <app-nova-spectrum [guide]="edu().novaGuide!" />
                }
              }
              @case ('verdict') {
                <app-score-and-takeaways
                  [scoreGuide]="edu().scoreGuide"
                  [takeaways]="edu().takeaways"
                  [aiScore]="report().healthScore"
                />
              }
            }
          </div>

          <!-- Previous / Next Chapter Editorial Footer -->
          <div class="pt-5 border-t-2 border-stone-900 dark:border-slate-600 flex items-center justify-between gap-4">
            @if (prevChapter(); as prev) {
              <button
                type="button"
                (click)="selectChapter(prev.id, true)"
                class="group text-left py-1.5 focus-visible:outline focus-visible:outline-2"
              >
                <span class="block font-mono-data text-[10px] uppercase tracking-widest text-stone-500 dark:text-slate-400">
                  ← Previous Chapter
                </span>
                <span class="font-editorial text-base font-bold text-stone-900 dark:text-slate-100 group-hover:underline">
                  {{ prev.num }} — {{ prev.title }}
                </span>
              </button>
            } @else {
              <span></span>
            }

            @if (nextChapter(); as next) {
              <button
                type="button"
                (click)="selectChapter(next.id, true)"
                class="group text-right py-1.5 focus-visible:outline focus-visible:outline-2 ml-auto"
              >
                <span class="block font-mono-data text-[10px] uppercase tracking-widest text-stone-500 dark:text-slate-400">
                  Next Chapter →
                </span>
                <span class="font-editorial text-base font-bold text-stone-900 dark:text-slate-100 group-hover:underline">
                  {{ next.num }} — {{ next.title }}
                </span>
              </button>
            } @else {
              <a
                href="#ask-truelabel-desk"
                class="group text-right py-1.5 ml-auto"
              >
                <span class="block font-mono-data text-[10px] uppercase tracking-widest text-stone-500 dark:text-slate-400">
                  Still Have Questions? ↓
                </span>
                <span class="font-editorial text-base font-bold text-stone-900 dark:text-amber-300 group-hover:underline">
                  Ask TrueLabel AI
                </span>
              </a>
            }
          </div>
        </div>
      </div>
    </div>
  `,
})
export class EditorialReportShellComponent {
  readonly report = input.required<AiReportResponse>();
  readonly productName = input<string>('Scanned Product');

  private readonly reportTop = viewChild<ElementRef<HTMLElement>>('reportTop');

  readonly activeChapterId = signal<ChapterId>('overview');

  readonly edu = computed(() => this.report().educationalGuide!);
  readonly detScore = computed(() => this.report().deterministicNutritionScore || this.report().nutritionScore);

  readonly chapters = computed<ChapterDef[]>(() => {
    const e = this.edu();
    const highAdditives = (e?.additiveGuide?.items || []).filter((a) => a.concernLevel === 'HIGH').length;
    const totalAdditives = (e?.additiveGuide?.items || []).length;
    const totalIngredients = (e?.ingredientGuide?.items || []).length;
    const hiddenSugarCount = (e?.ingredientGuide?.items || []).filter((i) => i.hiddenSugar).length;
    const totalSugar = e?.nutritionGuide?.nutrients?.find((n) => n.key === 'totalSugars');
    const claims = this.report().claimVerdicts || [];
    const nova = this.report().novaClass;
    const score = this.detScore()?.score ?? this.report().healthScore;

    return [
      {
        id: 'overview',
        num: '01',
        title: 'The Big Picture',
        shortTitle: 'Overview',
        highlightTone: 'NEUTRAL',
        highlightHint: 'Cover brief',
      },
      {
        id: 'ingredients',
        num: '02',
        title: 'Ingredient Detective',
        shortTitle: 'Ingredients',
        highlightTone: hiddenSugarCount > 0 ? 'AMBER' : 'NEUTRAL',
        highlightHint: hiddenSugarCount > 0 ? `${totalIngredients} items · ${hiddenSugarCount} added sugar` : `${totalIngredients} items`,
      },
      {
        id: 'nutrition',
        num: '03',
        title: 'Nutrition Decoded',
        shortTitle: 'Nutrition',
        highlightTone: totalSugar?.band === 'HIGH' ? 'CRIMSON' : totalSugar?.band === 'MODERATE' ? 'AMBER' : 'NEUTRAL',
        highlightHint: totalSugar?.band === 'HIGH' ? 'High sugar band' : 'Per 100g & refs',
      },
      {
        id: 'additives',
        num: '04',
        title: 'The Additive Lab',
        shortTitle: 'Additives',
        highlightTone: highAdditives > 0 ? 'CRIMSON' : totalAdditives > 0 ? 'AMBER' : 'EMERALD',
        highlightHint: totalAdditives === 0 ? 'None detected' : `${totalAdditives} decoded`,
      },
      {
        id: 'claims',
        num: '05',
        title: 'Claim Investigation',
        shortTitle: 'Claims',
        highlightTone: claims.some((c) => c.verdict === 'FALSE' || c.verdict === 'MISLEADING') ? 'CRIMSON' : claims.length > 0 ? 'AMBER' : 'NEUTRAL',
        highlightHint: claims.length === 0 ? 'No claims found' : `${claims.length} investigated`,
      },
      {
        id: 'processing',
        num: '06',
        title: 'Processing Explained',
        shortTitle: 'NOVA',
        highlightTone: nova === 4 ? 'CRIMSON' : nova === 3 ? 'AMBER' : 'EMERALD',
        highlightHint: nova ? `NOVA Group ${nova}` : 'Classification',
      },
      {
        id: 'verdict',
        num: '07',
        title: 'The Final Verdict',
        shortTitle: 'Verdict',
        highlightTone: (score ?? 50) < 40 ? 'CRIMSON' : (score ?? 50) >= 70 ? 'EMERALD' : 'AMBER',
        highlightHint: score !== null && score !== undefined ? `${score}/100 breakdown` : 'Takeaways',
      },
    ];
  });

  readonly activeIndex = computed(() => {
    const idx = this.chapters().findIndex((c) => c.id === this.activeChapterId());
    return idx >= 0 ? idx : 0;
  });

  readonly progressPercent = computed(() =>
    Math.round(((this.activeIndex() + 1) / this.chapters().length) * 100),
  );

  readonly prevChapter = computed(() => {
    const i = this.activeIndex();
    return i > 0 ? this.chapters()[i - 1] : null;
  });

  readonly nextChapter = computed(() => {
    const i = this.activeIndex();
    const list = this.chapters();
    return i < list.length - 1 ? list[i + 1] : null;
  });

  selectChapter(id: ChapterId, scrollTop: boolean): void {
    this.activeChapterId.set(id);
    if (scrollTop) {
      const el = this.reportTop()?.nativeElement;
      if (el && typeof el.scrollIntoView === 'function') {
        el.scrollIntoView({ behavior: 'smooth', block: 'start' });
      }
    }
  }

  dotClass(tone: ChapterDef['highlightTone']): string {
    switch (tone) {
      case 'CRIMSON': return 'bg-red-700 dark:bg-rose-400';
      case 'AMBER': return 'bg-amber-600 dark:bg-amber-400';
      case 'EMERALD': return 'bg-emerald-700 dark:bg-emerald-400';
      default: return 'bg-stone-400';
    }
  }

  scoreTextClass(): string {
    const s = this.detScore()?.score ?? this.report().healthScore;
    if (s === null || s === undefined) return 'text-stone-500 dark:text-slate-400';
    if (s >= 70) return 'text-emerald-700 dark:text-emerald-400';
    if (s >= 40) return 'text-amber-700 dark:text-amber-400';
    return 'text-red-700 dark:text-rose-400';
  }
}
