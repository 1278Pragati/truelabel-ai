import {
  ChangeDetectionStrategy,
  Component,
  OnInit,
  inject,
  signal,
} from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { debounceTime, distinctUntilChanged } from 'rxjs';
import { ProductsApiService } from '../../api/products-api.service';
import { UsersApiService } from '../../api/users-api.service';
import {
  ProductComparisonItem,
  ProductComparisonResponse,
  ProductSummary,
} from '../../core/models/compare.model';
import { ScanResponse } from '../../core/models/user.model';
import { ApiError } from '../../core/models/api-error.model';
import { formatNutrientValue } from '../../core/utils/nutrition.util';
import { NovaBadgeComponent } from '../../shared/components/nova-badge/nova-badge.component';
import { SkeletonComponent } from '../../shared/components/skeleton/skeleton.component';
import { SpinnerComponent } from '../../shared/components/spinner/spinner.component';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';

export interface ComparisonRowDef {
  key: string;
  winnerKey?: string;
  label: string;
  unit: string;
  getValue: (item: ProductComparisonItem) => number | null | undefined;
}

@Component({
  selector: 'app-compare',
  standalone: true,
  imports: [
    RouterLink,
    ReactiveFormsModule,
    NovaBadgeComponent,
    SkeletonComponent,
    SpinnerComponent,
    ErrorStateComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="w-full">
      <!-- Saturated Hot-Pink Manga Face-Off Masthead -->
      <section class="halftone-pink border-b-[3px] border-[#21162B] relative overflow-hidden py-10 px-4 sm:px-6">
        <div class="speedlines-overlay absolute inset-0 pointer-events-none" aria-hidden="true"></div>
        <div class="mx-auto max-w-7xl relative flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4">
          <div class="space-y-2">
            <span class="manga-box-sm bg-[#FFE58A] text-[#21162B] px-3 py-1 font-mono-data text-[10px] font-bold uppercase tracking-[0.18em] -rotate-1 inline-block">
              THE SHOWDOWN · SIDE BY SIDE
            </span>
            <h1 class="font-display text-6xl sm:text-7xl leading-[0.86] text-[#21162B]">
              FOOD <span class="text-[#FFF5DC] drop-shadow-[4px_4px_0_#21162B]">VS</span> <span class="font-editorial italic text-[#FFE58A] drop-shadow-[3px_3px_0_#21162B]">food</span>
            </h1>
            <p class="font-masthead text-sm sm:text-base font-bold text-[#21162B]/90 max-w-xl">
              Pit 2 to 4 products head-to-head on sugar, sodium, protein, fibre, additives &amp; NOVA score!
            </p>
          </div>

          @if (selectedProductIds().length > 0) {
            <button
              type="button"
              (click)="clearAllProducts()"
              class="manga-btn bg-[#FFF5DC] text-[#21162B] px-4 py-2 font-mono-data text-[11px] font-bold uppercase tracking-wider self-start sm:self-auto"
            >
              Clear Comparison
            </button>
          }
        </div>
      </section>

      <div class="mx-auto max-w-7xl px-4 py-8 sm:px-6 space-y-8">
      <!-- PRODUCT PICKER CARD -->
      <div class="manga-box-lg bg-[#FFFDF5] dark:bg-[#261836] p-6 space-y-4">
        <div class="flex flex-col md:flex-row md:items-center justify-between gap-3">
          <div>
            <h2 class="font-display text-2xl tracking-wide text-[#21162B] dark:text-[#FFF5DC]">Compared Products ({{ selectedProductIds().length }}/4)</h2>
            <p class="font-mono-data text-[11px] text-[#5C434B] dark:text-[#C9B7DE]">Select between 2 and 4 products to view side-by-side comparison matrix.</p>
          </div>

          <!-- Search Input -->
          <div class="relative w-full md:w-80">
            <label for="product-search-input" class="sr-only">Search products by name</label>
            <input
              id="product-search-input"
              type="text"
              [formControl]="searchControl"
              placeholder="Search catalog to add..."
              class="w-full border-2 border-[#21162B] bg-[#FFF5DC] dark:bg-[#191024] px-3.5 py-2 text-xs font-medium text-[#21162B] dark:text-[#FFF5DC] placeholder:text-[#6C567C] dark:placeholder:text-[#B9A5FF]/70 focus:outline-hidden focus:shadow-[3px_3px_0_#8528E8] disabled:opacity-50"
            />
            @if (isSearching()) {
              <div class="absolute right-3 top-2.5">
                <app-spinner size="sm" label="Searching..." />
              </div>
            }

            <!-- Autocomplete Results Dropdown -->
            @if (searchResults().length > 0 && searchControl.value) {
              <div class="absolute left-0 right-0 top-full mt-1.5 z-30 max-h-56 overflow-auto manga-box bg-[#FFFDF5] dark:bg-[#191024] p-1 text-xs divide-y divide-[#21162B]/15">
                @for (prod of searchResults(); track prod.id) {
                  <button
                    type="button"
                    (click)="addProductId(prod.id)"
                    [disabled]="isProductSelected(prod.id)"
                    class="w-full text-left px-3 py-2 hover:bg-[#FFE58A] hover:text-[#21162B] flex items-center justify-between gap-2 disabled:opacity-40 text-[#21162B] dark:text-[#FFF5DC]"
                  >
                    <span class="font-bold truncate">{{ prod.productName }}</span>
                    @if (isProductSelected(prod.id)) {
                      <span class="font-mono-data text-[10px] opacity-60 shrink-0">Already added</span>
                    } @else {
                      <span class="font-mono-data text-[10px] font-bold bg-[#8528E8] text-[#FFF5DC] px-1.5 py-0.5 shrink-0">+ Add</span>
                    }
                  </button>
                }
              </div>
            }
          </div>
        </div>

        <!-- Selected Product Chips -->
        <div class="flex flex-wrap items-center gap-2 pt-3 border-t-2 border-dashed border-[#21162B]/20 dark:border-[#FFF5DC]/20">
          @for (prod of comparison()?.products || selectedSummaries(); track prod.id) {
            <div class="inline-flex items-center gap-1.5 border-2 border-[#21162B] shadow-[2px_2px_0_#21162B] bg-[#B9A5FF] px-3 py-1 text-xs text-[#21162B] font-bold">
              <span class="truncate max-w-[180px]">{{ getProductName(prod) }}</span>
              <button
                type="button"
                (click)="removeProductId(prod.id)"
                [attr.aria-label]="'Remove ' + getProductName(prod) + ' from comparison'"
                class="p-0.5 text-[#21162B] hover:bg-[#FF557C] focus-visible:outline focus-visible:outline-2 focus-visible:outline-[#21162B]"
              >
                ✕
              </button>
            </div>
          }

          @if (selectedProductIds().length === 0) {
            <span class="font-mono-data text-xs text-[#5C434B] dark:text-[#C9B7DE] italic">No products chosen yet. Search above or pick from recent scans.</span>
          }
        </div>

        <!-- Quick Pick from Recent History -->
        @if (recentScans().length > 0 && selectedProductIds().length < 4) {
          <div class="pt-3 border-t-2 border-dashed border-[#21162B]/20 dark:border-[#FFF5DC]/20">
            <span class="font-mono-data text-[10px] font-bold text-[#5C434B] dark:text-[#FFE58A] uppercase tracking-widest block mb-2">Quick pick from recent history:</span>
            <div class="flex flex-wrap gap-1.5">
              @for (scan of recentScans(); track scan.scanId) {
                <button
                  type="button"
                  (click)="addProductId(scan.productId)"
                  [disabled]="isProductSelected(scan.productId)"
                  class="border-2 border-[#21162B] bg-[#FFF5DC] dark:bg-[#191024] px-2.5 py-1 font-mono-data text-[11px] font-bold text-[#21162B] dark:text-[#FFF5DC] hover:bg-[#FFE58A] hover:text-[#21162B] disabled:opacity-35 disabled:cursor-not-allowed transition-colors sticker-pop"
                >
                  + {{ scan.productName }}
                </button>
              }
            </div>
          </div>
        }
      </div>

      <!-- MAIN COMPARISON VIEW -->
      @if (isLoading()) {
        <!-- Skeleton Matrix -->
        <div class="rounded-2xl bg-white p-6 shadow-xs ring-1 ring-gray-200 space-y-4">
          <app-skeleton className="h-8 w-1/3" />
          <div class="grid grid-cols-2 sm:grid-cols-4 gap-4">
            <app-skeleton className="h-24 w-full" />
            <app-skeleton className="h-24 w-full" />
            <app-skeleton className="h-24 w-full" />
            <app-skeleton className="h-24 w-full" />
          </div>
          <app-skeleton className="h-64 w-full" />
        </div>
      } @else if (errorMessage()) {
        <!-- Error State -->
        <app-error-state
          title="Comparison unavailable"
          [message]="errorMessage()!"
          actionText="Retry"
          (action)="retryLoad()"
        />
      } @else if (selectedProductIds().length < 2) {
        <!-- Under 2 Products Prompt -->
        <div class="manga-box-lg bg-[#FFE58A] text-[#21162B] p-12 text-center space-y-3">
          <span class="text-5xl block" aria-hidden="true">⚡</span>
          <h2 class="font-display text-4xl sm:text-5xl tracking-wide">SELECT AT LEAST 2 PRODUCTS</h2>
          <p class="font-masthead text-sm font-medium max-w-md mx-auto">
            Pick between 2 and 4 food labels using the search box above or quick-pick from your recent issues!
          </p>
        </div>
      } @else if (comparison()) {
        <!-- ACTIVE COMPARISON CONTENT -->
        <div class="space-y-8">
          <!-- Overall Ranking Podium / Summary Cards -->
          <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            @for (item of comparison()!.products; track item.id; let idx = $index) {
              @let isFirst = getOverallRank(item.id) === 1;
              <div
                class="manga-box p-5 relative flex flex-col justify-between sticker-pop"
                [class]="isFirst ? 'bg-[#FFE58A] text-[#21162B]' : 'bg-[#FFFDF5] dark:bg-[#261836] text-[#21162B] dark:text-[#FFF5DC]'"
              >
                <!-- Rank Badge -->
                <div class="flex items-start justify-between gap-2 mb-3">
                  <span
                    class="inline-flex items-center gap-1 border-2 border-[#21162B] shadow-[2px_2px_0_#21162B] px-2.5 py-0.5 font-mono-data text-[10px] font-extrabold uppercase"
                    [class]="getRankBadgeClasses(getOverallRank(item.id))"
                  >
                    <span>{{ getRankIcon(getOverallRank(item.id)) }}</span>
                    <span>Rank #{{ getOverallRank(item.id) }}</span>
                  </span>

                  <a
                    [routerLink]="['/products', item.id]"
                    class="font-mono-data text-[10px] font-bold uppercase underline underline-offset-2"
                    [class]="isFirst ? 'text-[#8528E8] hover:text-[#21162B]' : 'text-[#8528E8] dark:text-[#FFE58A] hover:text-[#FF557C]'"
                  >
                    Details →
                  </a>
                </div>

                <!-- Product Name -->
                <div class="space-y-1">
                  <h3 class="font-display text-2xl tracking-wide leading-tight">
                    {{ item.name }}
                  </h3>
                  @if (item.barcode) {
                    <p class="font-mono-data text-[10px] opacity-70">#{{ item.barcode }}</p>
                  }
                </div>

                <!-- Score Highlight -->
                <div class="mt-4 pt-3 border-t-2 border-dashed flex items-center justify-between" [class]="isFirst ? 'border-[#21162B]/30' : 'border-[#21162B]/20 dark:border-[#FFF5DC]/20'">
                  <div>
                    <span class="font-mono-data text-[9px] uppercase font-bold opacity-70 block">Nutrition Score</span>
                    <div class="flex items-baseline gap-1.5 flex-wrap">
                      <span class="font-display text-4xl leading-none">
                        {{ item.nutritionScore?.score ?? '--' }}
                      </span>
                      <span class="font-mono-data text-xs opacity-70">/100</span>

                      @if (item.nutritionScore?.confidence) {
                        <span
                          data-testid="nutrition-confidence-badge"
                          class="ml-1 inline-flex items-center px-1.5 py-0.5 font-mono-data text-[9px] font-extrabold uppercase tracking-wider border border-[#21162B]"
                          [class.bg-[#a7f3d0]]="item.nutritionScore?.confidence === 'HIGH'"
                          [class.text-[#21162B]]="true"
                          [class.bg-[#FFE58A]]="item.nutritionScore?.confidence === 'MEDIUM'"
                          [class.bg-[#FF557C]]="item.nutritionScore?.confidence === 'LOW'"
                          [attr.title]="(item.nutritionScore?.missingNutrients && item.nutritionScore!.missingNutrients!.length > 0) ? 'Missing: ' + item.nutritionScore!.missingNutrients!.join(', ') : null"
                        >
                          {{ item.nutritionScore?.confidence }}
                        </span>
                      }
                    </div>
                  </div>

                  @if (item.healthScore !== null && item.healthScore !== undefined) {
                    <div class="text-right">
                      <span class="font-mono-data text-[9px] uppercase font-bold opacity-70 block">AI Health</span>
                      <span class="font-display text-2xl leading-none" [class]="isFirst ? 'text-[#8528E8]' : 'text-[#8528E8] dark:text-[#54DCE0]'">
                        {{ item.healthScore }}%
                      </span>
                    </div>
                  }
                </div>
              </div>
            }
          </div>

          <!-- SIDE-BY-SIDE NUTRITION TABLE (HORIZONTALLY SCROLLABLE WITH STICKY 1ST COLUMN) -->
          <div class="manga-box-lg bg-[#FFFDF5] dark:bg-[#261836] overflow-hidden">
            <div class="bg-[#54DCE0] text-[#21162B] border-b-[2.5px] border-[#21162B] p-4 sm:p-5 flex flex-wrap items-center justify-between gap-2">
              <div>
                <span class="font-mono-data text-[9px] font-bold uppercase tracking-[0.2em] block opacity-85">
                  HEAD-TO-HEAD MATRIX
                </span>
                <h2 class="font-display text-3xl leading-none tracking-wide">Per 100g Nutritional Breakdown</h2>
              </div>
              <p class="font-mono-data text-[10px] font-bold bg-[#FFF5DC] border-2 border-[#21162B] px-2.5 py-1">
                Standardized per 100g · 🏆 = Category Winner
              </p>
            </div>

            <div class="overflow-x-auto">
              <table class="w-full text-left border-collapse text-xs">
                <thead>
                  <tr class="bg-[#21162B] text-[#FFE58A] border-b-2 border-[#21162B]">
                    <th scope="col" class="sticky left-0 bg-[#21162B] z-20 py-3.5 px-4 font-mono-data text-[10px] font-bold uppercase tracking-widest min-w-[140px] sm:min-w-[180px] border-r border-[#FFF5DC]/20">
                      Nutrient (per 100g)
                    </th>
                    @for (item of comparison()!.products; track item.id) {
                      <th scope="col" class="py-3.5 px-4 font-display text-lg tracking-wide min-w-[160px] text-[#FFF5DC]">
                        {{ item.name }}
                      </th>
                    }
                  </tr>
                </thead>

                <tbody class="divide-y-2 divide-[#21162B]/15 dark:divide-[#FFF5DC]/15 text-[#21162B] dark:text-[#FFF5DC]">
                  @for (row of tableRows; track row.key) {
                    <tr class="hover:bg-[#FFE58A]/25 dark:hover:bg-[#8528E8]/15 transition-colors">
                      <!-- Sticky First Column -->
                      <th
                        scope="row"
                        class="sticky left-0 bg-[#FFF5DC] dark:bg-[#191024] z-10 py-3 px-4 font-masthead font-bold text-[#21162B] dark:text-[#FFF5DC] border-r-2 border-[#21162B]/20 dark:border-[#FFF5DC]/20"
                      >
                        {{ row.label }}
                      </th>

                      <!-- Product Columns -->
                      @for (item of comparison()!.products; track item.id) {
                        @let val = row.getValue(item);
                        @let isWin = isWinner(row.winnerKey, item.id, val);
                        <td
                          class="py-3 px-4 font-mono-data transition-colors"
                          [class.bg-[#a7f3d0]]="isWin"
                          [class.text-[#21162B]]="isWin"
                          [class.font-extrabold]="isWin"
                        >
                          <div class="flex items-center justify-between gap-2">
                            <span>{{ formatValue(val, row.unit) }}</span>

                            @if (isWin) {
                              <span
                                class="inline-flex items-center gap-1 border-2 border-[#21162B] shadow-[2px_2px_0_#21162B] bg-[#FFE58A] text-[#21162B] px-1.5 py-0.5 text-[9px] font-extrabold uppercase select-none -rotate-1"
                                title="Best value for {{ row.label }}"
                              >
                                <span>🏆</span>
                                <span>Best</span>
                              </span>
                            }
                          </div>
                        </td>
                      }
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          </div>

          <!-- DETAILED FACTORS & SAFETY SPECIMEN CARDS -->
          <div class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-5">
            @for (item of comparison()!.products; track item.id) {
              <div class="manga-box bg-[#FFFDF5] dark:bg-[#261836] overflow-hidden flex flex-col">
                <div class="bg-[#8528E8] text-[#FFF5DC] border-b-2 border-[#21162B] px-4 py-3">
                  <h3 class="font-display text-xl tracking-wide truncate">{{ item.name }}</h3>
                  <p class="font-mono-data text-[9px] uppercase tracking-widest text-[#FFE58A]">Scoring breakdown &amp; additives</p>
                </div>

                <div class="p-4 space-y-4 flex-1">
                  <!-- NOVA & AI Report Section -->
                  <div class="space-y-2">
                    <span class="font-mono-data text-[9px] font-bold uppercase tracking-widest text-[#5C434B] dark:text-[#C9B7DE] block">Processing &amp; Health</span>
                    @if (item.novaClass) {
                      <div class="flex items-center gap-2">
                        <app-nova-badge [novaClass]="item.novaClass" />
                      </div>
                    } @else {
                      <div class="border-2 border-dashed border-[#21162B]/30 dark:border-[#FFF5DC]/30 bg-[#FFF5DC] dark:bg-[#191024] p-2.5 text-[11px] text-[#3F2B50] dark:text-[#E4D4F7] flex items-center justify-between">
                        <span class="font-mono-data text-[10px]">No AI report yet</span>
                        <a [routerLink]="['/products', item.id]" class="font-mono-data text-[10px] font-bold text-[#8528E8] dark:text-[#FFE58A] hover:underline">
                          Generate →
                        </a>
                      </div>
                    }
                  </div>

                  <!-- Additives & Hidden Sugars -->
                  <div class="space-y-2 text-xs text-[#21162B] dark:text-[#E4D4F7]">
                    <div class="flex items-center justify-between border-b border-dashed border-[#21162B]/20 dark:border-[#FFF5DC]/20 pb-1.5">
                      <span class="font-mono-data text-[10px] font-bold uppercase">Detected Additives</span>
                      <span
                        class="font-mono-data font-extrabold px-2 py-0.5 border border-[#21162B]"
                        [class]="(item.additiveCount ?? 0) > 3 ? 'bg-[#FF557C] text-[#21162B]' : 'bg-[#FFF5DC] text-[#21162B]'"
                      >
                        {{ item.additiveCount ?? 0 }}
                      </span>
                    </div>

                    <div>
                      <span class="font-mono-data text-[9px] font-bold uppercase tracking-widest text-[#5C434B] dark:text-[#C9B7DE] block">Hidden Sugars</span>
                      @if ((item.hiddenSugars?.length ?? 0) > 0) {
                        <div class="flex flex-wrap gap-1 mt-1">
                          @for (sugar of item.hiddenSugars; track sugar) {
                            <span class="bg-[#FF873D] border border-[#21162B] px-1.5 py-0.5 font-mono-data text-[10px] font-bold text-[#21162B]">
                              {{ sugar }}
                            </span>
                          }
                        </div>
                      } @else {
                        <span class="font-mono-data text-[10px] opacity-60 italic">None detected</span>
                      }
                    </div>

                    <div>
                      <span class="font-mono-data text-[9px] font-bold uppercase tracking-widest text-[#5C434B] dark:text-[#C9B7DE] block">Allergens</span>
                      @if ((item.allergens?.length ?? 0) > 0) {
                        <div class="flex flex-wrap gap-1 mt-1">
                          @for (allergen of item.allergens; track allergen) {
                            <span class="bg-[#FF557C] border border-[#21162B] px-1.5 py-0.5 font-mono-data text-[10px] font-bold text-[#21162B]">
                              {{ allergen }}
                            </span>
                          }
                        </div>
                      } @else {
                        <span class="font-mono-data text-[10px] opacity-60 italic">None detected</span>
                      }
                    </div>
                  </div>

                  <!-- Expandable Contributing Factors Accordion -->
                  @if ((item.nutritionScore?.contributingFactors?.length ?? 0) > 0) {
                    <details class="text-xs group border-t-2 border-dashed border-[#21162B]/20 dark:border-[#FFF5DC]/20 pt-2">
                      <summary class="font-mono-data text-[10px] font-bold uppercase text-[#8528E8] dark:text-[#FFE58A] cursor-pointer list-none flex items-center justify-between select-none">
                        <span>Score factors ({{ item.nutritionScore?.contributingFactors?.length }})</span>
                        <span class="transition-transform group-open:rotate-180">▼</span>
                      </summary>
                      <ul class="mt-2 space-y-1 font-mono-data text-[10px] text-[#3F2B50] dark:text-[#E4D4F7] pl-2 border-l-2 border-[#8528E8]">
                        @for (factor of item.nutritionScore!.contributingFactors; track factor) {
                          <li>• {{ factor }}</li>
                        }
                      </ul>
                    </details>
                  }
                </div>
              </div>
            }
          </div>
        </div>
      }
      </div>
    </div>
  `,
})
export class CompareComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly productsApi = inject(ProductsApiService);
  private readonly usersApi = inject(UsersApiService);

  readonly searchControl = new FormControl<string>('');
  readonly isSearching = signal<boolean>(false);
  readonly searchResults = signal<ProductSummary[]>([]);
  readonly recentScans = signal<ScanResponse[]>([]);

  readonly selectedProductIds = signal<number[]>([]);
  readonly selectedSummaries = signal<{ id: number; productName: string }[]>([]);

  readonly comparison = signal<ProductComparisonResponse | null>(null);
  readonly isLoading = signal<boolean>(false);
  readonly errorMessage = signal<string | null>(null);

  readonly tableRows: ComparisonRowDef[] = [
    {
      key: 'energy',
      winnerKey: 'energy',
      label: 'Energy',
      unit: 'kcal',
      getValue: (i) => i.normalizedNutrition?.energyKcal,
    },
    {
      key: 'protein',
      winnerKey: 'protein',
      label: 'Protein',
      unit: 'g',
      getValue: (i) => i.normalizedNutrition?.proteinG,
    },
    {
      key: 'carbs',
      label: 'Carbohydrates',
      unit: 'g',
      getValue: (i) => i.normalizedNutrition?.carbohydratesG,
    },
    {
      key: 'sugar',
      winnerKey: 'sugar',
      label: 'Total Sugar',
      unit: 'g',
      getValue: (i) => i.normalizedNutrition?.totalSugarG,
    },
    {
      key: 'addedSugar',
      label: 'Added Sugar',
      unit: 'g',
      getValue: (i) => i.normalizedNutrition?.addedSugarG,
    },
    {
      key: 'fat',
      label: 'Total Fat',
      unit: 'g',
      getValue: (i) => i.normalizedNutrition?.totalFatG,
    },
    {
      key: 'satFat',
      winnerKey: 'satFat',
      label: 'Saturated Fat',
      unit: 'g',
      getValue: (i) => i.normalizedNutrition?.saturatedFatG,
    },
    {
      key: 'transFat',
      winnerKey: 'transFat',
      label: 'Trans Fat',
      unit: 'g',
      getValue: (i) => i.normalizedNutrition?.transFatG,
    },
    {
      key: 'fibre',
      winnerKey: 'fibre',
      label: 'Dietary Fibre',
      unit: 'g',
      getValue: (i) => i.normalizedNutrition?.fibreG,
    },
    {
      key: 'sodium',
      winnerKey: 'sodium',
      label: 'Sodium',
      unit: 'mg',
      getValue: (i) => i.normalizedNutrition?.sodiumMg,
    },
  ];

  ngOnInit(): void {
    // 1. Listen to query params as the SINGLE SOURCE OF TRUTH
    this.route.queryParamMap.subscribe((params) => {
      const idsParam = params.get('ids');
      const parsedIds = this.parseIds(idsParam);
      this.selectedProductIds.set(parsedIds);

      if (parsedIds.length >= 4) {
        this.searchControl.disable({ emitEvent: false });
      } else {
        this.searchControl.enable({ emitEvent: false });
      }

      if (parsedIds.length >= 2 && parsedIds.length <= 4) {
        this.fetchComparison(parsedIds);
      } else {
        this.comparison.set(null);
        this.isLoading.set(false);
      }
    });

    // 2. Setup debounced catalog search
    this.searchControl.valueChanges
      .pipe(debounceTime(300), distinctUntilChanged())
      .subscribe((query) => {
        if (!query || query.trim().length < 2) {
          this.searchResults.set([]);
          return;
        }
        this.isSearching.set(true);
        this.productsApi.searchProducts(query.trim(), 10).subscribe({
          next: (res) => {
            this.searchResults.set(res.content || []);
            this.isSearching.set(false);
          },
          error: () => {
            this.isSearching.set(false);
          },
        });
      });

    // 3. Load recent scans for quick pick
    this.usersApi.getUserScans(0, 10).subscribe({
      next: (res) => {
        // Deduplicate recent scans by productId
        const seen = new Set<number>();
        const content = (res.content || []) as ScanResponse[];
        const unique = content.filter((s: ScanResponse) => {
          if (seen.has(s.productId)) return false;
          seen.add(s.productId);
          return true;
        });
        this.recentScans.set(unique);
      },
    });
  }

  getProductName(item: ProductComparisonItem | { id: number; productName: string }): string {
    if ('name' in item && typeof item.name === 'string') {
      return item.name;
    }
    if ('productName' in item && typeof item.productName === 'string') {
      return item.productName;
    }
    return `Product #${item.id}`;
  }

  parseIds(param: string | null | undefined): number[] {
    if (!param) return [];
    return param
      .split(',')
      .map((s) => parseInt(s.trim(), 10))
      .filter((num) => !Number.isNaN(num) && num > 0)
      .filter((num, idx, arr) => arr.indexOf(num) === idx);
  }

  fetchComparison(ids: number[]): void {
    this.isLoading.set(true);
    this.errorMessage.set(null);

    this.productsApi.compareProducts(ids).subscribe({
      next: (res) => {
        this.comparison.set(res);
        this.isLoading.set(false);
      },
      error: (err: unknown) => {
        this.isLoading.set(false);
        if (err instanceof ApiError) {
          if (err.status === 404) {
            this.errorMessage.set('One or more selected products could not be found.');
          } else {
            this.errorMessage.set(err.friendlyMessage);
          }
        } else {
          this.errorMessage.set('Failed to calculate product comparison.');
        }
      },
    });
  }

  retryLoad(): void {
    const ids = this.selectedProductIds();
    if (ids.length >= 2) {
      this.fetchComparison(ids);
    }
  }

  isProductSelected(id: number): boolean {
    return this.selectedProductIds().includes(id);
  }

  addProductId(id: number): void {
    const current = this.selectedProductIds();
    if (current.includes(id) || current.length >= 4) return;
    const next = [...current, id];
    this.updateQueryParam(next);
    this.searchControl.setValue('');
    this.searchResults.set([]);
  }

  removeProductId(id: number): void {
    const next = this.selectedProductIds().filter((currId) => currId !== id);
    this.updateQueryParam(next);
  }

  clearAllProducts(): void {
    this.updateQueryParam([]);
  }

  private updateQueryParam(ids: number[]): void {
    this.router.navigate([], {
      relativeTo: this.route,
      queryParams: ids.length > 0 ? { ids: ids.join(',') } : {},
    });
  }

  // Row and winner logic
  formatValue(val: number | null | undefined, unit: string): string {
    return formatNutrientValue(val, unit);
  }

  isWinner(winnerKey: string | undefined, productId: number, value: number | null | undefined): boolean {
    if (!winnerKey || value === null || value === undefined) {
      return false;
    }
    const winnersMap = this.comparison()?.winners;
    if (!winnersMap) return false;
    const winnerIds = winnersMap[winnerKey] || winnersMap[this.normalizeWinnerKey(winnerKey)];
    return Array.isArray(winnerIds) && winnerIds.includes(productId);
  }

  private normalizeWinnerKey(k: string): string {
    if (k === 'satFat') return 'saturatedFat';
    if (k === 'saturatedFat') return 'satFat';
    return k;
  }

  // Overall ranking helpers
  getOverallRank(productId: number): number {
    const ranking = this.comparison()?.overallRanking || [];
    const idx = ranking.indexOf(productId);
    return idx >= 0 ? idx + 1 : 4;
  }

  getRankIcon(rank: number): string {
    switch (rank) {
      case 1:
        return '🥇';
      case 2:
        return '🥈';
      case 3:
        return '🥉';
      default:
        return '🏅';
    }
  }

  getRankBadgeClasses(rank: number): string {
    switch (rank) {
      case 1:
        return 'bg-amber-100 text-amber-900 border border-amber-300';
      case 2:
        return 'bg-slate-100 text-slate-800 border border-slate-300';
      case 3:
        return 'bg-amber-50 text-amber-800 border border-amber-200';
      default:
        return 'bg-gray-100 text-gray-700 border border-gray-200';
    }
  }
}
