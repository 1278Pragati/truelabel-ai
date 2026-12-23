import { ChangeDetectionStrategy, Component, input, signal } from '@angular/core';
import { AdditiveEducationGuide } from '../../../core/models/product.model';
import { LearningJourneyComponent } from './learning-journey.component';

@Component({
  selector: 'app-additive-decoder',
  standalone: true,
  imports: [LearningJourneyComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <article class="space-y-6">
      <!-- Masthead -->
      <header class="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-3 border-b-[3px] border-[#21162B] dark:border-[#FFE58A] pb-4">
        <div class="space-y-1.5">
          <span class="manga-box-sm bg-[#FF557C] text-[#21162B] px-2.5 py-0.5 font-mono-data text-[10px] font-bold uppercase tracking-widest inline-block -rotate-1">
            04 — The Additive Lab · Specimen Index
          </span>
          <h3 class="font-display text-4xl sm:text-5xl tracking-tight text-[#21162B] dark:text-[#FFF5DC] leading-none">
            INS &amp; E-NUMBER INDEX
          </h3>
          <p class="font-editorial italic text-sm sm:text-base text-[#5C434B] dark:text-[#FFE58A]">
            Every numbered additive decoded individually — without blanket fear-mongering.
          </p>
        </div>

        <button
          type="button"
          (click)="showCheatSheet.update((v) => !v)"
          class="self-start sm:self-auto manga-btn bg-[#FFE58A] text-[#21162B] font-mono-data text-[10px] font-bold uppercase tracking-wider px-4 py-2 shrink-0"
        >
          {{ showCheatSheet() ? 'Hide Field Guide −' : 'Show Range Guide (100s–900s) +' }}
        </button>
      </header>

      <app-learning-journey
        lookingAt="Numbered additive codes extracted from the pack."
        labelShows="Individual INS/E codes and functional categories."
        meaning="Why each is used, plus regulated safety context."
        lesson="A code alone does not equal danger—always inspect context."
      />

      <p class="font-reading text-base text-stone-700 dark:text-slate-300 leading-relaxed">
        {{ guide().overview }}
      </p>

      <!-- Collapsible E-Number Reference Monograph -->
      @if (showCheatSheet()) {
        <div class="overflow-x-auto border-t-2 border-b-2 border-stone-950 dark:border-slate-500 bg-white dark:bg-slate-900/60">
          <table class="w-full text-left text-xs border-collapse">
            <thead>
              <tr class="border-b border-stone-300 dark:border-slate-700 font-mono-data text-[10px] uppercase tracking-widest text-stone-500 dark:text-slate-400">
                <th class="px-4 py-2.5">Range</th>
                <th class="px-4 py-2.5">Class</th>
                <th class="px-4 py-2.5">Typical Function</th>
                <th class="px-4 py-2.5 hidden sm:table-cell">Examples</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-stone-200 dark:divide-slate-800">
              @for (row of rangeGuide; track row.range) {
                <tr>
                  <td class="px-4 py-2.5 font-mono-data font-bold whitespace-nowrap" [class]="row.color">{{ row.range }}</td>
                  <td class="px-4 py-2.5 font-bold text-stone-900 dark:text-slate-100">{{ row.category }}</td>
                  <td class="px-4 py-2.5 text-stone-600 dark:text-slate-300">{{ row.purpose }}</td>
                  <td class="px-4 py-2.5 font-mono-data text-[10px] text-stone-500 dark:text-slate-400 hidden sm:table-cell">{{ row.examples }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }

      <!-- Individual Additive Specimen Grid -->
      @if (guide().items.length === 0) {
        <div class="border-l-4 border-emerald-700 dark:border-emerald-400 bg-emerald-50/40 dark:bg-emerald-950/20 px-5 py-4 space-y-1">
          <h4 class="font-editorial text-lg font-bold text-emerald-900 dark:text-emerald-200">No INS / E-Number Additives Detected</h4>
          <p class="text-xs text-stone-700 dark:text-slate-300 leading-relaxed">
            None of the extracted ingredients matched a numbered food additive code in our reference catalog.
          </p>
        </div>
      } @else {
        <div class="grid grid-cols-1 md:grid-cols-2 gap-4">
          @for (item of guide().items; track item.code; let idx = $index) {
            @let isExpanded = expandedCodes().has(item.code);
            <article class="manga-box bg-[#FFFDF5] dark:bg-[#191024] p-5 flex flex-col gap-3">
              <div class="flex items-start justify-between gap-3">
                <div class="space-y-1 min-w-0">
                  <div class="flex flex-wrap items-center gap-2 font-mono-data text-[10px]">
                    <span class="font-bold bg-stone-950 text-white dark:bg-slate-200 dark:text-slate-950 px-1.5 py-0.5">
                      {{ item.insLabel || item.code }}
                    </span>
                    <span class="uppercase tracking-wider text-stone-500 dark:text-slate-400">
                      {{ item.functionalCategory }}
                    </span>
                  </div>
                  <h4 class="font-editorial text-lg font-bold text-stone-950 dark:text-slate-50 leading-snug">
                    {{ item.name }}
                  </h4>
                </div>
                <span class="shrink-0 ink-stamp px-2 py-0.5 text-[9px]" [class]="concernStampClass(item.concernLevel)">
                  {{ concernLabel(item.concernLevel) }}
                </span>
              </div>

              <p class="text-xs text-stone-700 dark:text-slate-300 leading-relaxed">
                {{ item.plainEnglishPurpose }}
              </p>

              <button
                type="button"
                (click)="toggleCode(item.code)"
                [attr.aria-expanded]="isExpanded"
                class="mt-auto self-start font-mono-data text-[10px] font-bold uppercase tracking-wider text-stone-900 dark:text-amber-300 hover:underline"
              >
                {{ isExpanded ? 'Hide dossier −' : 'Read safety & product dossier +' }}
              </button>

              @if (isExpanded) {
                <div class="pt-3 border-t border-stone-200 dark:border-slate-700 space-y-2.5 text-xs">
                  <div>
                    <span class="broadsheet-kicker text-[9px] text-stone-500 dark:text-slate-400 block mb-0.5">Role in This Product</span>
                    <p class="text-stone-800 dark:text-slate-200 leading-relaxed">{{ item.roleInThisProduct }}</p>
                  </div>
                  <div>
                    <span class="broadsheet-kicker text-[9px] text-stone-500 dark:text-slate-400 block mb-0.5">Regulatory &amp; Safety Context</span>
                    <p class="text-stone-800 dark:text-slate-200 leading-relaxed">{{ item.regulatoryAndSafetyContext }}</p>
                  </div>
                  @if (item.source) {
                    <p class="font-mono-data text-[10px] text-stone-500 dark:text-slate-400">
                      Sources: {{ item.source }}
                    </p>
                  }
                </div>
              }
            </article>
          }
        </div>
      }
    </article>
  `,
})
export class AdditiveDecoderComponent {
  readonly guide = input.required<AdditiveEducationGuide>();

  readonly showCheatSheet = signal<boolean>(false);
  readonly expandedCodes = signal<Set<string>>(new Set());

  readonly rangeGuide = [
    { range: '100s', category: 'Food Colours', purpose: 'Add or restore colour (natural pigments & synthetic dyes)', examples: '100 Curcumin, 102 Tartrazine, 171 Titanium Dioxide', color: 'text-red-700 dark:text-rose-400' },
    { range: '200s', category: 'Preservatives', purpose: 'Slow microbial spoilage to extend shelf life', examples: '202 Potassium Sorbate, 211 Sodium Benzoate', color: 'text-amber-700 dark:text-amber-400' },
    { range: '300s', category: 'Antioxidants & Acids', purpose: 'Prevent oxidation and balance pH/tartness', examples: '300 Ascorbic Acid, 322 Lecithin, 330 Citric Acid', color: 'text-emerald-700 dark:text-emerald-400' },
    { range: '400s', category: 'Emulsifiers & Stabilisers', purpose: 'Keep oil/water blended and hold texture', examples: '412 Guar Gum, 414 Acacia, 476 PGPR', color: 'text-sky-700 dark:text-sky-400' },
    { range: '500s', category: 'Anti-caking & Raising', purpose: 'Prevent clumping or help dough rise', examples: '500 Baking Soda, 551 Silicon Dioxide', color: 'text-stone-700 dark:text-slate-300' },
    { range: '900s', category: 'Glazing & Sweeteners', purpose: 'Surface sheen or low-calorie sweetness', examples: '903 Carnauba Wax, 955 Sucralose', color: 'text-teal-700 dark:text-teal-400' },
  ];

  toggleCode(code: string): void {
    this.expandedCodes.update((prev) => {
      const next = new Set(prev);
      if (next.has(code)) next.delete(code);
      else next.add(code);
      return next;
    });
  }

  concernLabel(level: string): string {
    switch (level?.toUpperCase()) {
      case 'HIGH': return 'Higher Scrutiny';
      case 'MEDIUM': return 'Moderate Note';
      default: return 'Low Concern';
    }
  }

  concernStampClass(level: string): string {
    switch (level?.toUpperCase()) {
      case 'HIGH': return 'border-red-700 text-red-800 dark:border-rose-400 dark:text-rose-300';
      case 'MEDIUM': return 'border-amber-700 text-amber-800 dark:border-amber-400 dark:text-amber-300';
      default: return 'border-emerald-700 text-emerald-800 dark:border-emerald-400 dark:text-emerald-300';
    }
  }
}
