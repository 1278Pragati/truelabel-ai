import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { ProductOverviewGuide } from '../../../core/models/product.model';
import { LearningJourneyComponent } from './learning-journey.component';
import type { ChapterId } from './editorial-report-shell.component';

@Component({
  selector: 'app-report-overview',
  standalone: true,
  imports: [LearningJourneyComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <article class="space-y-7">
      <!-- Front-Page Editorial Masthead -->
      <header class="space-y-3 border-b-[3px] border-[#21162B] dark:border-[#FFE58A] pb-5">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <span class="manga-box-sm bg-[#8528E8] text-[#FFF5DC] px-3 py-0.5 font-mono-data text-[10px] font-bold uppercase tracking-[0.14em] -rotate-1 inline-block">
            01 — The Big Picture · Cover Brief
          </span>
          @if (overview().category) {
            <span class="manga-box-sm bg-[#54DCE0] text-[#21162B] font-mono-data text-[10px] uppercase tracking-widest px-3 py-0.5 font-bold rotate-1">
              {{ overview().category }}
            </span>
          }
        </div>

        <h3 class="font-display text-4xl sm:text-6xl tracking-tight text-[#21162B] dark:text-[#FFF5DC] leading-[0.95]">
          {{ overview().headline }}
        </h3>

        <p class="font-editorial italic text-base sm:text-lg text-[#5C434B] dark:text-[#FFE58A] leading-snug">
          {{ overview().whatLabelReveals }}
        </p>
      </header>

      <!-- 4-Step Learning Journey -->
      <app-learning-journey
        lookingAt="Front-page summary of this scanned package."
        labelShows="Key extracted facts, score, and processing class."
        meaning="How the main takeaways connect before you read deeper."
        lesson="Start with the big picture, then verify ingredients & numbers."
      />

      <!-- Two-Column Broadsheet Lead + Key Facts Masthead -->
      <div class="grid grid-cols-1 xl:grid-cols-[minmax(0,1fr)_240px] gap-8 items-start">
        <div class="space-y-4">
          <p class="editorial-drop-cap font-reading text-base sm:text-[17px] text-stone-800 dark:text-slate-200 leading-[1.72]">
            {{ overview().introduction }}
          </p>

          @if (overview().dataLimitations.length > 0) {
            <div class="border-l-2 border-amber-600 dark:border-amber-400 pl-4 py-1 space-y-1.5 bg-amber-50/50 dark:bg-amber-950/20 pr-3">
              <span class="broadsheet-kicker text-amber-800 dark:text-amber-300 block">
                Editor's Note · Limits of This Scan
              </span>
              <ul class="space-y-1 text-xs text-stone-700 dark:text-slate-300 list-disc pl-4">
                @for (lim of overview().dataLimitations; track lim) {
                  <li>{{ lim }}</li>
                }
              </ul>
            </div>
          }
        </div>

        <!-- Zine Fact Box Sidebar -->
        <aside class="manga-box py-5 space-y-4 bg-[#FFE58A] text-[#21162B] px-5">
          <div>
            <span class="broadsheet-kicker text-stone-500 dark:text-slate-400 block">
              At-a-Glance Score
            </span>
            <div class="flex items-baseline gap-1 mt-1">
              <span class="font-editorial text-5xl font-bold tabular-nums leading-none" [class]="scoreColorClass()">
                {{ score() ?? '--' }}
              </span>
              <span class="font-mono-data text-xs text-stone-500 dark:text-slate-400">/100</span>
            </div>
            <p class="font-mono-data text-[10px] text-stone-500 dark:text-slate-400 mt-1.5">
              {{ confidence() ? confidence() + ' confidence' : 'Deterministic rule score' }}
              @if (aiScore() !== null && aiScore() !== undefined) {
                · AI est: {{ aiScore() }}
              }
            </p>
          </div>

          <div class="pt-3 border-t border-stone-300 dark:border-slate-700 space-y-1">
            <span class="broadsheet-kicker text-stone-500 dark:text-slate-400 block">
              Processing Group
            </span>
            <span
              class="inline-block ink-stamp px-2.5 py-1 text-xs"
              [class]="novaStampClass()"
            >
              NOVA {{ novaClass() ?? '--' }}
            </span>
          </div>

          <button
            type="button"
            (click)="jumpToChapter.emit('verdict')"
            class="w-full text-left font-mono-data text-[10px] uppercase tracking-wider font-bold text-stone-900 dark:text-amber-300 hover:underline pt-2 border-t border-stone-300 dark:border-slate-700"
          >
            Jump to full score math →
          </button>
        </aside>
      </div>

      <!-- Front-Page Key Discoveries (Ruled Newspaper Columns — color ONLY on top accent rule) -->
      @if (overview().keyTakeaways.length > 0) {
        <section class="space-y-3 pt-2">
          <span class="broadsheet-kicker text-stone-500 dark:text-slate-400 block">
            Front-Page Discoveries · Read These First
          </span>
          <div class="grid grid-cols-1 md:grid-cols-3 gap-0 border border-stone-300 dark:border-slate-700 divide-y md:divide-y-0 md:divide-x divide-stone-300 dark:divide-slate-700 bg-white dark:bg-slate-900/60">
            @for (item of overview().keyTakeaways; track item.title) {
              <div class="p-4 space-y-1.5 border-t-[3px]" [class]="discoveryRuleClass(item.tone)">
                <div class="flex items-center justify-between gap-2">
                  <span class="font-mono-data text-[10px] font-bold uppercase tracking-widest" [class]="discoveryLabelClass(item.tone)">
                    {{ toneLabel(item.tone) }}
                  </span>
                </div>
                <h4 class="font-editorial text-base font-bold text-stone-950 dark:text-slate-50 leading-snug">
                  {{ item.title }}
                </h4>
                <p class="text-xs text-stone-700 dark:text-slate-300 leading-relaxed">
                  {{ item.detail }}
                </p>
              </div>
            }
          </div>
        </section>
      }

      <!-- 7-Chapter Table of Contents Cards -->
      <section class="pt-2 space-y-3">
        <span class="broadsheet-kicker text-stone-500 dark:text-slate-400 block">
          Inside This Edition · Jump to Any Chapter
        </span>
        <div class="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 border-t border-l border-stone-300 dark:border-slate-700">
          @for (ch of editionIndex; track ch.id) {
            <button
              type="button"
              (click)="jumpToChapter.emit(ch.id)"
              class="text-left p-3.5 border-r border-b border-stone-300 dark:border-slate-700 bg-white dark:bg-slate-900/40 hover:bg-stone-100 dark:hover:bg-slate-800/70 transition-colors group"
            >
              <div class="flex items-baseline justify-between gap-2">
                <span class="font-display text-3xl text-[#8528E8] dark:text-[#FFE58A]">{{ ch.num }}</span>
                <span class="font-mono-data text-[10px] font-bold text-[#21162B] dark:text-[#54DCE0]">Read →</span>
              </div>
              <span class="block text-xs font-bold uppercase tracking-wider text-stone-900 dark:text-slate-100 mt-1">
                {{ ch.title }}
              </span>
              <span class="block text-[11px] text-stone-500 dark:text-slate-400 mt-0.5 leading-snug">
                {{ ch.desc }}
              </span>
            </button>
          }
        </div>
      </section>
    </article>
  `,
})
export class ReportOverviewComponent {
  readonly overview = input.required<ProductOverviewGuide>();
  readonly score = input<number | null | undefined>(null);
  readonly aiScore = input<number | null | undefined>(null);
  readonly confidence = input<string | null | undefined>(null);
  readonly novaClass = input<number | null | undefined>(null);
  readonly jumpToChapter = output<ChapterId>();

  readonly editionIndex: { id: ChapterId; num: string; title: string; desc: string }[] = [
    { id: 'ingredients', num: '02', title: 'Ingredient Detective', desc: 'Descending weight rule & hidden sugars.' },
    { id: 'nutrition', num: '03', title: 'Nutrition Decoded', desc: 'Teaspoons, fats & daily benchmarks.' },
    { id: 'additives', num: '04', title: 'The Additive Lab', desc: 'Every INS / E-number decoded solo.' },
    { id: 'claims', num: '05', title: 'Claim Investigation', desc: 'Marketing words vs label evidence.' },
    { id: 'processing', num: '06', title: 'Processing Explained', desc: 'The 4-stage Monteiro NOVA scale.' },
    { id: 'verdict', num: '07', title: 'The Final Verdict', desc: 'Exact score math & shopper lessons.' },
  ];

  scoreColorClass(): string {
    const s = this.score();
    if (s === null || s === undefined) return 'text-stone-500 dark:text-slate-400';
    if (s >= 70) return 'text-emerald-700 dark:text-emerald-400';
    if (s >= 40) return 'text-amber-700 dark:text-amber-400';
    return 'text-red-700 dark:text-rose-400';
  }

  novaStampClass(): string {
    switch (this.novaClass()) {
      case 1: return 'border-emerald-700 text-emerald-800 dark:border-emerald-400 dark:text-emerald-300';
      case 2: return 'border-amber-700 text-amber-800 dark:border-amber-400 dark:text-amber-300';
      case 3: return 'border-blue-700 text-blue-800 dark:border-blue-400 dark:text-blue-300';
      case 4: return 'border-red-700 text-red-800 dark:border-rose-400 dark:text-rose-300';
      default: return 'border-stone-500 text-stone-700 dark:border-slate-500 dark:text-slate-300';
    }
  }

  discoveryRuleClass(tone: string): string {
    switch (tone?.toUpperCase()) {
      case 'GOOD': return 'border-t-emerald-700 dark:border-t-emerald-400';
      case 'WATCH': return 'border-t-red-700 dark:border-t-rose-400';
      default: return 'border-t-amber-600 dark:border-t-amber-400';
    }
  }

  discoveryLabelClass(tone: string): string {
    switch (tone?.toUpperCase()) {
      case 'GOOD': return 'text-emerald-800 dark:text-emerald-400';
      case 'WATCH': return 'text-red-800 dark:text-rose-400';
      default: return 'text-amber-800 dark:text-amber-400';
    }
  }

  toneLabel(tone: string): string {
    switch (tone?.toUpperCase()) {
      case 'GOOD': return 'Positive';
      case 'WATCH': return 'Watch Out';
      default: return 'Key Note';
    }
  }
}
