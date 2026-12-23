import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';
import { Composition } from '../../../core/models/product.model';
import {
  NutritionBasisMode,
  canShowPer100g,
  canShowPerServing,
  formatNutrientValue,
  getScaledNutrient,
} from '../../../core/utils/nutrition.util';

@Component({
  selector: 'app-nutrition-table',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="h-full manga-box bg-[#FFFDF5] dark:bg-[#261836] overflow-hidden flex flex-col">
      <!-- Saturated Cyan Infographic Header -->
      <div class="bg-[#54DCE0] dark:bg-[#329aa0] text-[#21162B] border-b-[2.5px] border-[#21162B] px-5 py-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div>
          <span class="font-mono-data text-[9px] font-bold uppercase tracking-[0.2em] block opacity-80">
            DATA SHEET · TABULAR
          </span>
          <h2 class="font-display text-3xl leading-none tracking-wide">NUTRITION FACTS</h2>
          <p class="font-mono-data text-[11px] font-bold mt-0.5">
            Serving: <span class="underline">{{ composition()?.servingSize || 'not declared' }}</span>
            @if (composition()?.servingsPerPackage) {
              • {{ composition()?.servingsPerPackage }} servings/pack
            }
          </p>
        </div>

        <!-- Chunky Manga Toggle Switch -->
        <div class="inline-flex border-2 border-[#21162B] bg-[#FFF5DC] font-mono-data text-[10px] font-bold uppercase shadow-[2px_2px_0_#21162B] shrink-0" role="group" aria-label="Nutrition Basis Toggle">
          <button
            type="button"
            (click)="setMode('PER_100G')"
            [disabled]="!is100gAvailable()"
            [attr.title]="!is100gAvailable() ? 'Per-100g basis cannot be calculated without serving weight' : ''"
            class="px-3 py-1.5 transition-colors focus-visible:outline focus-visible:outline-2"
            [class.bg-[#21162B]]="mode() === 'PER_100G'"
            [class.text-[#FFE58A]]="mode() === 'PER_100G'"
            [class.text-[#21162B]]="mode() !== 'PER_100G'"
            [class.opacity-40]="!is100gAvailable()"
            [class.cursor-not-allowed]="!is100gAvailable()"
          >
            Per 100g
          </button>
          <button
            type="button"
            (click)="setMode('PER_SERVING')"
            [disabled]="!isServingAvailable()"
            [attr.title]="!isServingAvailable() ? 'Per-serving values are unavailable' : ''"
            class="px-3 py-1.5 border-l-2 border-[#21162B] transition-colors focus-visible:outline focus-visible:outline-2"
            [class.bg-[#21162B]]="mode() === 'PER_SERVING'"
            [class.text-[#FFE58A]]="mode() === 'PER_SERVING'"
            [class.text-[#21162B]]="mode() !== 'PER_SERVING'"
            [class.opacity-40]="!isServingAvailable()"
            [class.cursor-not-allowed]="!isServingAvailable()"
          >
            Per Serving
          </button>
        </div>
      </div>

      <div class="p-5 flex-1 flex flex-col">
        <!-- Pop Sticker Quick Nutrient Highlights -->
        @if (quickHighlights().length > 0) {
          <div class="flex flex-wrap gap-2 pb-4 border-b-2 border-dashed border-[#21162B]/25 dark:border-[#FFE58A]/30">
            @for (h of quickHighlights(); track h.label) {
              <span
                class="inline-flex items-center gap-1 px-2.5 py-0.5 font-mono-data text-[10px] font-bold uppercase border-2 border-[#21162B] shadow-[2px_2px_0_#21162B]"
                [class]="h.classes"
              >
                <span>{{ h.icon }}</span>
                <span>{{ h.label }}</span>
              </span>
            }
          </div>
        }

        <!-- High-Contrast Editorial Nutrition Ledger -->
        <dl class="divide-y-2 divide-[#21162B]/15 dark:divide-[#FFF5DC]/15 text-sm mt-2">
          <div class="flex justify-between items-baseline py-2.5 px-2 -mx-2 bg-[#FFE58A]/60 dark:bg-[#8528E8]/25 font-bold text-[#21162B] dark:text-[#FFF5DC]">
            <dt class="font-masthead font-extrabold">Energy (Calories)</dt>
            <dd class="font-display text-2xl tracking-wide leading-none">{{ formatEnergy() }}</dd>
          </div>
          <div class="flex justify-between py-2 text-[#21162B] dark:text-[#FFF5DC] font-semibold">
            <dt>Total Fat</dt>
            <dd class="font-mono-data">{{ formatVal(composition()?.totalFatG, 'g') }}</dd>
          </div>
          <div class="flex justify-between py-1.5 pl-4 text-xs text-[#3F2B50] dark:text-[#C9B7DE]">
            <dt>↳ Saturated Fat</dt>
            <dd class="font-mono-data font-medium">{{ formatVal(composition()?.saturatedFatG, 'g') }}</dd>
          </div>
          <div class="flex justify-between py-1.5 pl-4 text-xs text-[#3F2B50] dark:text-[#C9B7DE]">
            <dt>↳ Trans Fat</dt>
            <dd class="font-mono-data font-medium">{{ formatVal(composition()?.transFatG, 'g') }}</dd>
          </div>
          <div class="flex justify-between py-2 text-[#21162B] dark:text-[#FFF5DC] font-semibold">
            <dt>Carbohydrates</dt>
            <dd class="font-mono-data">{{ formatVal(composition()?.carbohydratesG, 'g') }}</dd>
          </div>
          <div class="flex justify-between py-1.5 pl-4 text-xs text-[#3F2B50] dark:text-[#C9B7DE]">
            <dt>↳ Total Sugars</dt>
            <dd class="font-mono-data font-medium">{{ formatVal(composition()?.totalSugarG, 'g') }}</dd>
          </div>
          <div class="flex justify-between py-1.5 pl-6 text-xs text-[#6C567C] dark:text-[#B9A5FF]">
            <dt>↳ Added Sugars</dt>
            <dd class="font-mono-data">{{ formatVal(composition()?.addedSugarG, 'g') }}</dd>
          </div>
          <div class="flex justify-between py-2 text-[#21162B] dark:text-[#FFF5DC] font-semibold">
            <dt>Dietary Fibre</dt>
            <dd class="font-mono-data">{{ formatVal(composition()?.fibreG, 'g') }}</dd>
          </div>
          <div class="flex justify-between py-2 text-[#21162B] dark:text-[#FFF5DC] font-semibold">
            <dt>Protein</dt>
            <dd class="font-mono-data">{{ formatVal(composition()?.proteinG, 'g') }}</dd>
          </div>
          <div class="flex justify-between py-2 text-[#21162B] dark:text-[#FFF5DC] font-semibold">
            <dt>Sodium</dt>
            <dd class="font-mono-data">{{ formatVal(composition()?.sodiumMg, 'mg') }}</dd>
          </div>

          @if (additionalNutrientsList().length > 0) {
            @for (item of additionalNutrientsList(); track item.key) {
              <div class="flex justify-between py-1.5 text-xs text-[#3F2B50] dark:text-[#C9B7DE]">
                <dt>{{ item.key }}</dt>
                <dd class="font-mono-data">{{ item.value }}</dd>
              </div>
            }
          }
        </dl>
      </div>
    </div>
  `,
})
export class NutritionTableComponent {
  readonly composition = input<Composition | null | undefined>(null);

  readonly mode = signal<NutritionBasisMode>('PER_100G');

  readonly is100gAvailable = computed(() => canShowPer100g(this.composition()));
  readonly isServingAvailable = computed(() => canShowPerServing(this.composition()));

  readonly additionalNutrientsList = computed(() => {
    const raw = this.composition()?.additionalNutrients;
    if (!raw) return [];
    return Object.entries(raw)
      .filter(([k]) => k.toLowerCase() !== 'basis')
      .map(([key, value]) => ({ key, value }));
  });

  readonly quickHighlights = computed(() => {
    const comp = this.composition();
    if (!comp) return [];
    const items: { label: string; icon: string; classes: string }[] = [];

    const sugar = getScaledNutrient(comp.totalSugarG, 'PER_100G', comp);
    if (sugar !== null && sugar !== undefined) {
      if (sugar <= 5) {
        items.push({
          label: 'Low Sugar',
          icon: '●',
          classes: 'bg-green-50 text-green-800 border-green-200 dark:bg-emerald-950/50 dark:text-emerald-300 dark:border-emerald-800/60',
        });
      } else if (sugar <= 22.5) {
        items.push({
          label: 'Moderate Sugar',
          icon: '●',
          classes: 'bg-amber-50 text-amber-800 border-amber-200 dark:bg-amber-950/50 dark:text-amber-300 dark:border-amber-800/60',
        });
      } else {
        items.push({
          label: 'High Sugar',
          icon: '●',
          classes: 'bg-red-50 text-red-800 border-red-200 dark:bg-rose-950/50 dark:text-rose-300 dark:border-rose-800/60',
        });
      }
    }

    const satFat = getScaledNutrient(comp.saturatedFatG, 'PER_100G', comp);
    if (satFat !== null && satFat !== undefined) {
      if (satFat <= 1.5) {
        items.push({
          label: 'Low Sat. Fat',
          icon: '●',
          classes: 'bg-green-50 text-green-800 border-green-200 dark:bg-emerald-950/50 dark:text-emerald-300 dark:border-emerald-800/60',
        });
      } else if (satFat > 5) {
        items.push({
          label: 'High Sat. Fat',
          icon: '●',
          classes: 'bg-red-50 text-red-800 border-red-200 dark:bg-rose-950/50 dark:text-rose-300 dark:border-rose-800/60',
        });
      }
    }

    const sodium = getScaledNutrient(comp.sodiumMg, 'PER_100G', comp);
    if (sodium !== null && sodium !== undefined) {
      if (sodium <= 120) {
        items.push({
          label: 'Low Salt',
          icon: '●',
          classes: 'bg-green-50 text-green-800 border-green-200 dark:bg-emerald-950/50 dark:text-emerald-300 dark:border-emerald-800/60',
        });
      } else if (sodium > 600) {
        items.push({
          label: 'High Salt',
          icon: '●',
          classes: 'bg-red-50 text-red-800 border-red-200 dark:bg-rose-950/50 dark:text-rose-300 dark:border-rose-800/60',
        });
      }
    }

    const protein = getScaledNutrient(comp.proteinG, 'PER_100G', comp);
    if (protein !== null && protein !== undefined && protein >= 10) {
      items.push({
        label: 'Protein Rich',
        icon: '★',
        classes: 'bg-blue-50 text-blue-800 border-blue-200 dark:bg-blue-950/50 dark:text-blue-300 dark:border-blue-800/60',
      });
    }

    const fibre = getScaledNutrient(comp.fibreG, 'PER_100G', comp);
    if (fibre !== null && fibre !== undefined && fibre >= 6) {
      items.push({
        label: 'High Fibre',
        icon: '★',
        classes: 'bg-emerald-50 text-emerald-800 border-emerald-200 dark:bg-emerald-950/50 dark:text-emerald-300 dark:border-emerald-800/60',
      });
    }

    return items;
  });

  setMode(m: NutritionBasisMode): void {
    if (m === 'PER_100G' && !this.is100gAvailable()) return;
    if (m === 'PER_SERVING' && !this.isServingAvailable()) return;
    this.mode.set(m);
  }

  formatVal(rawVal: number | null | undefined, unit: string): string {
    const scaled = getScaledNutrient(rawVal, this.mode(), this.composition());
    return formatNutrientValue(scaled, unit);
  }

  formatEnergy(): string {
    const scaled = getScaledNutrient(this.composition()?.energyKcal, this.mode(), this.composition());
    return formatNutrientValue(scaled, 'kcal');
  }
}
