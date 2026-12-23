import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'app-learning-journey',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="grid grid-cols-2 lg:grid-cols-4 border-2 border-[#21162B] shadow-[3px_3px_0_#21162B] overflow-hidden text-[11px]">
      <div class="p-3 bg-[#8528E8]/15 dark:bg-[#8528E8]/25 border-b-2 lg:border-b-0 border-r-2 border-[#21162B]">
        <span class="inline-block font-mono-data text-[9px] font-bold uppercase tracking-widest bg-[#8528E8] text-[#FFF5DC] px-1.5 py-0.5 mb-1">
          I · Looking At
        </span>
        <p class="text-[#21162B] dark:text-[#FFF5DC] font-medium leading-snug">{{ lookingAt() }}</p>
      </div>

      <div class="p-3 bg-[#FF557C]/15 dark:bg-[#FF557C]/20 border-b-2 lg:border-b-0 lg:border-r-2 border-[#21162B]">
        <span class="inline-block font-mono-data text-[9px] font-bold uppercase tracking-widest bg-[#FF557C] text-[#21162B] px-1.5 py-0.5 mb-1">
          II · Label Shows
        </span>
        <p class="text-[#21162B] dark:text-[#FFF5DC] font-medium leading-snug">{{ labelShows() }}</p>
      </div>

      <div class="p-3 bg-[#54DCE0]/20 dark:bg-[#54DCE0]/15 border-r-2 border-[#21162B]">
        <span class="inline-block font-mono-data text-[9px] font-bold uppercase tracking-widest bg-[#54DCE0] text-[#21162B] px-1.5 py-0.5 mb-1">
          III · Means
        </span>
        <p class="text-[#21162B] dark:text-[#FFF5DC] font-medium leading-snug">{{ meaning() }}</p>
      </div>

      <div class="p-3 bg-[#FFE58A]/55 dark:bg-[#FFE58A]/20">
        <span class="inline-block font-mono-data text-[9px] font-bold uppercase tracking-widest bg-[#FFE58A] text-[#21162B] border border-[#21162B] px-1.5 py-0.5 mb-1">
          IV · Takeaway
        </span>
        <p class="text-[#21162B] dark:text-[#FFF5DC] font-medium leading-snug">{{ lesson() }}</p>
      </div>
    </div>
  `,
})
export class LearningJourneyComponent {
  readonly lookingAt = input.required<string>();
  readonly labelShows = input.required<string>();
  readonly meaning = input.required<string>();
  readonly lesson = input.required<string>();
}
