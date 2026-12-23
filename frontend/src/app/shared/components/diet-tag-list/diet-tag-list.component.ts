import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { TagResult } from '../../../core/models/product.model';
import { getDietTagVisuals } from '../../../core/utils/insight-ui.util';

interface DietTagItem {
  id: string;
  name: string;
  result: TagResult | null;
}

@Component({
  selector: 'app-diet-tag-list',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="manga-box bg-[#FFFDF5] dark:bg-[#261836] overflow-hidden">
      <div class="bg-[#B9A5FF] text-[#21162B] border-b-[2.5px] border-[#21162B] px-5 py-3.5 flex flex-wrap items-baseline justify-between gap-2">
        <h2 class="font-display text-3xl leading-none tracking-wide">DIETARY SUITABILITY STAMPS</h2>
        <span class="font-mono-data text-[10px] font-bold uppercase tracking-widest opacity-80">
          5 RULE CHECKS
        </span>
      </div>

      <div class="p-5 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3">
        @for (item of tagItems(); track item.id) {
          @let visuals = getVisuals(item.result?.value);
          <div
            class="border-2 border-[#21162B] shadow-[3px_3px_0_#21162B] p-3 flex flex-col justify-between gap-2 sticker-pop"
            [class]="visuals.badgeClasses"
          >
            <div class="flex items-start justify-between gap-1.5">
              <span class="font-masthead font-black text-sm text-[#21162B] dark:text-[#FFF5DC]">{{ item.name }}</span>
              <span class="inline-flex items-center gap-1 font-mono-data text-[9px] font-bold uppercase px-1.5 py-0.5 bg-[#FFFDF5] text-[#21162B] border border-[#21162B] shrink-0">
                <span aria-hidden="true">{{ visuals.icon }}</span>
                <span>{{ visuals.label }}</span>
              </span>
            </div>
            <p class="text-[11px] text-[#21162B]/85 dark:text-[#F0E3FF] leading-snug">
              {{ item.result?.reason || 'Based on declared label ingredients.' }}
            </p>
          </div>
        }
      </div>
    </div>
  `,
})
export class DietTagListComponent {
  readonly dietTags = input<Record<string, TagResult> | null | undefined>(null);

  readonly supportedTags = [
    { key: 'VEGAN', label: 'Vegan' },
    { key: 'VEGETARIAN', label: 'Vegetarian' },
    { key: 'GLUTEN_FREE', label: 'Gluten-Free' },
    { key: 'DAIRY_FREE', label: 'Dairy-Free' },
    { key: 'KETO', label: 'Keto' },
  ];

  readonly tagItems = computed<DietTagItem[]>(() => {
    const tags = this.dietTags() || {};
    return this.supportedTags.map((st) => ({
      id: st.key,
      name: st.label,
      result: tags[st.key] || null,
    }));
  });

  getVisuals(val: boolean | null | undefined) {
    return getDietTagVisuals(val);
  }
}
