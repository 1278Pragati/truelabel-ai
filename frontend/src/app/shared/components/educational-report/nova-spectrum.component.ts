import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { NovaEducationGuide } from '../../../core/models/product.model';
import { LearningJourneyComponent } from './learning-journey.component';

@Component({
  selector: 'app-nova-spectrum',
  standalone: true,
  imports: [LearningJourneyComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <article class="space-y-6">
      <header class="space-y-1.5 border-b-[3px] border-[#21162B] dark:border-[#FFE58A] pb-4">
        <span class="manga-box-sm bg-[#FF873D] text-[#21162B] px-2.5 py-0.5 font-mono-data text-[10px] font-bold uppercase tracking-widest inline-block -rotate-1">
          06 — Processing Explained · Monteiro NOVA System
        </span>
        <h3 class="font-display text-4xl sm:text-5xl tracking-tight text-[#21162B] dark:text-[#FFF5DC] leading-none">
          HOW WAS THIS FOOD MADE?
        </h3>
        <p class="font-editorial italic text-sm sm:text-base text-[#5C434B] dark:text-[#FFE58A]">
          Four stages from whole agricultural food to industrial formulation.
        </p>
      </header>

      <app-learning-journey
        lookingAt="The 4-group NOVA processing framework."
        labelShows="Which group this product lands in—and why."
        meaning="Measures extent & purpose of industrial processing."
        lesson="NOVA is a processing lens, not a medical risk score."
      />

      <!-- 4-Column Pop-Poster NOVA Spectrum -->
      <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        @for (grp of guide().groups; track grp.groupNumber) {
          <div
            class="border-[2.5px] border-[#21162B] p-5 flex flex-col gap-3 transition-transform"
            [class]="grp.currentProduct
              ? activeCellClass(grp.groupNumber) + ' shadow-[6px_6px_0_#21162B] -translate-y-1'
              : 'bg-[#FFFDF5] dark:bg-[#191024] opacity-70 shadow-[3px_3px_0_#21162B]'"
          >
            <div class="flex items-center justify-between gap-2">
              <span class="font-mono-data text-[10px] font-bold uppercase tracking-widest" [class]="labelColorClass(grp.groupNumber)">
                Group {{ grp.groupNumber }}
              </span>
              @if (grp.currentProduct) {
                <span class="ink-stamp px-1.5 py-0.5 text-[9px]" [class]="activeStampClass(grp.groupNumber)">
                  This Product
                </span>
              }
            </div>

            <!-- Minimalist Editorial SVG Processing Metaphor -->
            <div class="py-1" [class]="labelColorClass(grp.groupNumber)" aria-hidden="true">
              @switch (grp.groupNumber) {
                @case (1) {
                  <svg class="h-10 w-10" viewBox="0 0 40 40" fill="none" stroke="currentColor" stroke-width="1.8">
                    <path d="M20 34C20 22 10 18 10 10C18 10 22 16 20 34Z" />
                    <path d="M20 26C20 18 28 14 31 8C24 8 20 14 20 26Z" />
                  </svg>
                }
                @case (2) {
                  <svg class="h-10 w-10" viewBox="0 0 40 40" fill="none" stroke="currentColor" stroke-width="1.8">
                    <path d="M20 6C20 6 11 18 11 25C11 30 15 34 20 34C25 34 29 30 29 25C29 18 20 6 20 6Z" />
                  </svg>
                }
                @case (3) {
                  <svg class="h-10 w-10" viewBox="0 0 40 40" fill="none" stroke="currentColor" stroke-width="1.8">
                    <rect x="9" y="12" width="22" height="20" rx="2" />
                    <path d="M9 18H31" />
                    <path d="M15 8H25V12H15Z" />
                  </svg>
                }
                @default {
                  <svg class="h-10 w-10" viewBox="0 0 40 40" fill="none" stroke="currentColor" stroke-width="1.8">
                    <path d="M6 32V20L15 26V20L24 26V14L34 14V32H6Z" />
                    <path d="M28 14V7H32V14" />
                  </svg>
                }
              }
            </div>

            <h4 class="font-editorial text-lg font-bold text-stone-950 dark:text-slate-50 leading-snug">
              {{ grp.title }}
            </h4>
            <p class="text-xs text-stone-700 dark:text-slate-300 leading-relaxed">
              {{ grp.shortDescription }}
            </p>
            <div class="mt-auto pt-3 border-t border-stone-200 dark:border-slate-700/70">
              <span class="broadsheet-kicker text-[9px] text-stone-500 dark:text-slate-400 block">Examples</span>
              <p class="text-[11px] text-stone-600 dark:text-slate-400 mt-0.5 leading-snug">{{ grp.examples }}</p>
            </div>
          </div>
        }
      </div>

      <!-- Product-Specific Reasoning + Balanced Caveat -->
      <div class="grid grid-cols-1 lg:grid-cols-2 gap-8 pt-2">
        <div class="space-y-3 border-t-2 border-stone-950 dark:border-slate-400 pt-4">
          <span class="broadsheet-kicker text-stone-600 dark:text-slate-300 block">
            Evidence Behind NOVA {{ guide().assignedClass }}
          </span>
          <p class="font-reading text-base text-stone-900 dark:text-slate-100 leading-relaxed">
            {{ guide().headlineReasoning }}
          </p>
          @if (guide().supportingIngredients.length > 0) {
            <div class="flex flex-wrap gap-1.5 pt-1">
              @for (clue of guide().supportingIngredients; track clue) {
                <span class="font-mono-data text-[10px] border border-stone-400 dark:border-slate-600 px-2 py-0.5 text-stone-800 dark:text-slate-200">
                  {{ clue }}
                </span>
              }
            </div>
          }
        </div>

        <div class="space-y-3 border-t-2 border-amber-600 dark:border-amber-400 pt-4">
          <div>
            <span class="broadsheet-kicker text-stone-600 dark:text-slate-300 block mb-1">
              Why Processing Level Matters
            </span>
            <p class="text-xs text-stone-700 dark:text-slate-300 leading-relaxed">{{ guide().whyItMatters }}</p>
          </div>
          <div class="pt-3 border-t border-stone-200 dark:border-slate-700">
            <span class="broadsheet-kicker text-amber-800 dark:text-amber-400 block mb-1">
              What NOVA Does &amp; Does Not Tell You
            </span>
            <p class="text-xs text-stone-700 dark:text-slate-300 leading-relaxed">{{ guide().whatNovaDoesAndDoesNotTellYou }}</p>
          </div>
        </div>
      </div>

      <p class="font-mono-data text-[10px] text-stone-500 dark:text-slate-400">
        Source: Monteiro et al., NOVA Food Classification System (Public Health Nutrition, 2019).
      </p>
    </article>
  `,
})
export class NovaSpectrumComponent {
  readonly guide = input.required<NovaEducationGuide>();

  labelColorClass(group: number): string {
    switch (group) {
      case 1: return 'text-emerald-700 dark:text-emerald-400';
      case 2: return 'text-amber-700 dark:text-amber-400';
      case 3: return 'text-sky-700 dark:text-sky-400';
      default: return 'text-red-700 dark:text-rose-400';
    }
  }

  activeCellClass(group: number): string {
    switch (group) {
      case 1: return 'bg-[#a7f3d0] text-[#21162B]';
      case 2: return 'bg-[#FFE58A] text-[#21162B]';
      case 3: return 'bg-[#54DCE0] text-[#21162B]';
      default: return 'bg-[#FF557C] text-[#21162B]';
    }
  }

  activeStampClass(group: number): string {
    switch (group) {
      case 1: return 'border-emerald-700 text-emerald-800 dark:border-emerald-400 dark:text-emerald-300';
      case 2: return 'border-amber-700 text-amber-800 dark:border-amber-400 dark:text-amber-300';
      case 3: return 'border-sky-700 text-sky-800 dark:border-sky-400 dark:text-sky-300';
      default: return 'border-red-700 text-red-800 dark:border-rose-400 dark:text-rose-300';
    }
  }
}
