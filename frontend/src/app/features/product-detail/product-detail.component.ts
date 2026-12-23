import {
  ChangeDetectionStrategy,
  Component,
  OnInit,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import {
  FormArray,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { DatePipe } from '@angular/common';
import { ProductDetailService } from './product-detail.service';
import { AuthService } from '../../core/services/auth.service';
import { ToastService } from '../../core/services/toast.service';
import { ProductsApiService } from '../../api/products-api.service';
import {
  AdditiveInsight,
  Claim,
  Composition,
  Ingredient,
  ProductChatTurn,
  ProductResponse,
} from '../../core/models/product.model';
import { ApiError } from '../../core/models/api-error.model';
import {
  CLAIM_CATEGORIES,
  compositionSugarValidator,
  computeProductPatch,
  ingredientSumValidator,
  nonNegativeNutrientValidator,
} from '../../core/utils/product-edit.util';

import {
  compressImage,
  isValidImageType,
  MAX_IMAGE_SIZE_BYTES,
} from '../../core/utils/image-compressor.util';

import { VerdictBannerComponent } from '../../shared/components/verdict-banner/verdict-banner.component';
import { NutritionTableComponent } from '../../shared/components/nutrition-table/nutrition-table.component';
import {
  IngredientChipComponent,
  IngredientChipType,
} from '../../shared/components/ingredient-chip/ingredient-chip.component';
import { DietTagListComponent } from '../../shared/components/diet-tag-list/diet-tag-list.component';
import { HealthGaugeComponent } from '../../shared/components/health-gauge/health-gauge.component';
import { NovaBadgeComponent } from '../../shared/components/nova-badge/nova-badge.component';
import { ClaimVerdictCardComponent } from '../../shared/components/claim-verdict-card/claim-verdict-card.component';
import { EditorialReportShellComponent } from '../../shared/components/educational-report/editorial-report-shell.component';
import { ConfirmDialogComponent } from '../../shared/components/confirm-dialog/confirm-dialog.component';
import { SpinnerComponent } from '../../shared/components/spinner/spinner.component';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';
import { SkeletonComponent } from '../../shared/components/skeleton/skeleton.component';

@Component({
  selector: 'app-product-detail',
  standalone: true,
  imports: [
    DatePipe,
    RouterLink,
    ReactiveFormsModule,
    VerdictBannerComponent,
    NutritionTableComponent,
    IngredientChipComponent,
    DietTagListComponent,
    HealthGaugeComponent,
    NovaBadgeComponent,
    ClaimVerdictCardComponent,
    EditorialReportShellComponent,
    ConfirmDialogComponent,
    SpinnerComponent,
    ErrorStateComponent,
    SkeletonComponent,
  ],
  providers: [ProductDetailService],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './product-detail.component.html',
})
export class ProductDetailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  readonly productService = inject(ProductDetailService);
  private readonly authService = inject(AuthService);
  private readonly toast = inject(ToastService);
  private readonly productsApi = inject(ProductsApiService);

  readonly claimCategories = CLAIM_CATEGORIES;
  readonly showRegenerateConfirm = signal<boolean>(false);
  readonly showDeleteConfirm = signal<boolean>(false);
  readonly isSavingEdit = signal<boolean>(false);
  readonly adminEditServerError = signal<string | null>(null);

  // Inline Supplemental Photo Uploader State
  readonly showSupplementUploader = signal<boolean>(false);
  readonly supplementPhotos = signal<{ id: string; fileName: string; previewUrl: string; blob: Blob; sizeLabel: string }[]>([]);
  readonly isSupplementing = signal<boolean>(false);
  readonly isRefreshingUrl = signal<boolean>(false);
  readonly supplementError = signal<string | null>(null);

  // Product AI Chat State
  readonly chatMessages = signal<ProductChatTurn[]>([]);
  readonly chatInput = signal<string>('');
  readonly isChatSending = signal<boolean>(false);
  readonly chatError = signal<string | null>(null);
  readonly suggestedQuestions = signal<string[]>([
    'Why is the first sweetener or oil used here?',
    'Are these additives approved in India (FSSAI)?',
    'Does this fit my dietary profile?',
  ]);

  readonly product = computed(() => this.productService.product());
  readonly isAdmin = computed(() => this.authService.role() === 'ADMIN');

  readonly ingredientsList = computed<Ingredient[]>(() => this.product()?.ingredients || []);

  private static readonly PLANT_MILK_PHRASES = [
    'coconut milk',
    'soy milk',
    'soya milk',
    'almond milk',
    'oat milk',
    'rice milk',
    'cashew milk',
  ];

  // Map ingredients to their allergen, additive, or hidden sugar classification
  readonly ingredientsWithInsights = computed(() => {
    const ings = this.ingredientsList();
    const ins = this.productService.insights();
    const allergens = (ins?.allergens || []).map((a) => a.toLowerCase()).filter(Boolean);
    const mayContain = (ins?.mayContainAllergens || []).map((m) => m.toLowerCase()).filter(Boolean);
    const hiddenSugars = (ins?.hiddenSugars || []).map((s) => s.toLowerCase()).filter(Boolean);
    const additives = ins?.additives || [];

    return ings.map((ing) => {
      const lower = (ing.name || '').toLowerCase();
      let type: IngredientChipType = 'STANDARD';
      let matchedAdditive: AdditiveInsight | null = null;

      const foundAdditive = additives.find((add) => {
        const nameLower = add.name?.toLowerCase() ?? '';
        const codeLower = add.code?.toLowerCase() ?? '';
        return (
          (nameLower && this.matchesInsightTerm(lower, nameLower)) ||
          (codeLower && this.matchesInsightTerm(lower, codeLower))
        );
      });

      if (foundAdditive) {
        type = 'ADDITIVE';
        matchedAdditive = foundAdditive;
      } else if (this.matchesAnyAllergen(lower, allergens)) {
        type = 'ALLERGEN';
      } else if (this.matchesAnyAllergen(lower, mayContain)) {
        type = 'MAY_CONTAIN';
      } else if (hiddenSugars.some((sugar) => this.matchesInsightTerm(lower, sugar))) {
        type = 'HIDDEN_SUGAR';
      }

      return {
        name: ing.name,
        percentage: ing.percentage,
        type,
        additive: matchedAdditive,
      };
    });
  });

  private matchesAnyAllergen(ingredientLower: string, allergenTerms: string[]): boolean {
    return allergenTerms.some((term) => {
      if (
        term === 'milk' &&
        ProductDetailComponent.PLANT_MILK_PHRASES.some((phrase) => ingredientLower.includes(phrase))
      ) {
        return ingredientLower === 'milk';
      }
      return this.matchesInsightTerm(ingredientLower, term);
    });
  }

  private matchesInsightTerm(ingredientLower: string, termLower: string): boolean {
    if (!ingredientLower || !termLower) {
      return false;
    }
    if (ingredientLower === termLower) {
      return true;
    }
    const escaped = termLower.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    return new RegExp(`\\b${escaped}\\b`, 'i').test(ingredientLower);
  }

  // ADMIN Edit Reactive Form
  readonly editForm = new FormGroup({
    productName: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(1), Validators.maxLength(255)],
    }),
    category: new FormControl('', {
      nonNullable: true,
      validators: [Validators.maxLength(255)],
    }),
    ingredients: new FormArray<FormGroup>(
      [],
      [ingredientSumValidator()],
    ),
    claims: new FormArray<FormGroup>([]),
    composition: new FormGroup(
      {
        servingSize: new FormControl(''),
        energyKcal: new FormControl<number | null>(null, [nonNegativeNutrientValidator]),
        totalFatG: new FormControl<number | null>(null, [nonNegativeNutrientValidator]),
        saturatedFatG: new FormControl<number | null>(null, [nonNegativeNutrientValidator]),
        transFatG: new FormControl<number | null>(null, [nonNegativeNutrientValidator]),
        carbohydratesG: new FormControl<number | null>(null, [nonNegativeNutrientValidator]),
        totalSugarG: new FormControl<number | null>(null, [nonNegativeNutrientValidator]),
        addedSugarG: new FormControl<number | null>(null, [nonNegativeNutrientValidator]),
        fibreG: new FormControl<number | null>(null, [nonNegativeNutrientValidator]),
        proteinG: new FormControl<number | null>(null, [nonNegativeNutrientValidator]),
        sodiumMg: new FormControl<number | null>(null, [nonNegativeNutrientValidator]),
      },
      [compositionSugarValidator()],
    ),
  });

  get ingredientsFormArray(): FormArray<FormGroup> {
    return this.editForm.controls.ingredients as FormArray<FormGroup>;
  }

  get claimsFormArray(): FormArray<FormGroup> {
    return this.editForm.controls.claims as FormArray<FormGroup>;
  }

  constructor() {
    effect(() => {
      const p = this.product();
      if (p) {
        this.populateEditForm(p);
      }
    });
  }

  ngOnInit(): void {
    this.route.paramMap.subscribe((params) => {
      const idParam = params.get('id');
      if (idParam) {
        const id = parseInt(idParam, 10);
        if (!Number.isNaN(id)) {
          this.productService.loadAllSections(id);
        }
      }
    });
  }

  reloadAll(): void {
    const id = this.product()?.id;
    if (id) {
      this.productService.loadAllSections(id);
    }
  }

  sourceBadgeClass(type: string): string {
    switch (type) {
      case 'IMAGE':
        return 'bg-purple-100 text-purple-800 dark:bg-purple-950/60 dark:text-purple-300 border border-purple-200 dark:border-purple-800/60';
      case 'BARCODE':
        return 'bg-blue-100 text-blue-800 dark:bg-blue-950/60 dark:text-blue-300 border border-blue-200 dark:border-blue-800/60';
      case 'URL':
        return 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950/60 dark:text-emerald-300 border border-emerald-200 dark:border-emerald-800/60';
      default:
        return 'bg-gray-100 text-gray-800 dark:bg-slate-800 dark:text-slate-300 border border-gray-200 dark:border-slate-700';
    }
  }

  navigateToCompleteWithPhoto(): void {
    const p = this.product();
    if (p?.barcode) {
      this.router.navigate(['/scan'], { queryParams: { barcode: p.barcode, tab: 'LABEL' } });
    } else if (p?.id) {
      this.router.navigate(['/scan'], {
        queryParams: { productId: p.id, productName: p.productName, tab: 'LABEL' },
      });
    } else {
      this.router.navigate(['/scan'], { queryParams: { tab: 'LABEL' } });
    }
  }

  toggleSupplementUploader(): void {
    this.showSupplementUploader.update((v) => !v);
    this.supplementError.set(null);
  }

  refreshFromSourceUrl(): void {
    const p = this.product();
    if (!p?.id || !p?.sourceUrl || this.isRefreshingUrl()) return;

    this.isRefreshingUrl.set(true);
    this.supplementError.set(null);

    this.productsApi.processProductUrl(p.sourceUrl, true).subscribe({
      next: () => {
        this.isRefreshingUrl.set(false);
        this.toast.success('Re-extracted product details from URL');
        this.productService.loadAllSections(p.id);
      },
      error: (err: unknown) => {
        this.isRefreshingUrl.set(false);
        this.toast.error(err instanceof ApiError ? err.friendlyMessage : 'Could not re-extract details from URL');
      },
    });
  }

  async onSupplementFilesSelected(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    if (!input.files || input.files.length === 0) return;
    this.supplementError.set(null);

    for (const file of Array.from(input.files)) {
      if (this.supplementPhotos().length >= 5) {
        this.supplementError.set('You can attach up to 5 photos at once.');
        break;
      }
      if (!isValidImageType(file)) {
        this.supplementError.set('Only JPEG, PNG, and WebP images are supported.');
        continue;
      }
      try {
        const previewUrl = URL.createObjectURL(file);
        const compressed = await compressImage(file);
        if (compressed.size > MAX_IMAGE_SIZE_BYTES) {
          URL.revokeObjectURL(previewUrl);
          this.supplementError.set(`"${file.name}" exceeds 2 MB after compression.`);
          continue;
        }
        this.supplementPhotos.update((list) => [
          ...list,
          {
            id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
            fileName: file.name,
            previewUrl,
            blob: compressed,
            sizeLabel: `${Math.round(compressed.size / 1024)} KB`,
          },
        ]);
      } catch {
        this.supplementError.set('Failed to process selected photo.');
      }
    }
    input.value = '';
  }

  removeSupplementPhoto(id: string): void {
    const target = this.supplementPhotos().find((p) => p.id === id);
    if (target) URL.revokeObjectURL(target.previewUrl);
    this.supplementPhotos.update((list) => list.filter((p) => p.id !== id));
  }

  submitSupplementPhotos(): void {
    const id = this.product()?.id;
    const photos = this.supplementPhotos();
    if (!id || photos.length === 0) return;

    this.isSupplementing.set(true);
    this.supplementError.set(null);

    this.productsApi
      .supplementProductLabelImages(
        id,
        photos.map((p) => p.blob),
      )
      .subscribe({
        next: () => {
          this.isSupplementing.set(false);
          photos.forEach((p) => URL.revokeObjectURL(p.previewUrl));
          this.supplementPhotos.set([]);
          this.showSupplementUploader.set(false);
          this.toast.success('Product details updated from label photos');
          this.productService.loadAllSections(id);
        },
        error: (err: unknown) => {
          this.isSupplementing.set(false);
          this.supplementError.set(
            err instanceof ApiError ? err.friendlyMessage : 'Failed to extract details from photos.',
          );
        },
      });
  }

  onGenerateReport(force: boolean): void {
    const id = this.product()?.id;
    if (id) {
      this.productService.generateReport(id, force);
    }
  }

  onConfirmRegenerate(): void {
    this.showRegenerateConfirm.set(false);
    this.onGenerateReport(true);
  }

  sendChatMessage(prefill?: string): void {
    const productId = this.product()?.id;
    const raw = (prefill ?? this.chatInput()).trim();
    if (!productId || !raw || this.isChatSending()) {
      return;
    }

    const historySnapshot = this.chatMessages().slice(-8);
    this.chatMessages.update((msgs) => [...msgs, { role: 'user', content: raw }]);
    if (!prefill) {
      this.chatInput.set('');
    }
    this.isChatSending.set(true);
    this.chatError.set(null);

    this.productsApi
      .chatAboutProduct(productId, {
        message: raw,
        history: historySnapshot,
      })
      .subscribe({
        next: (res) => {
          this.isChatSending.set(false);
          this.chatMessages.update((msgs) => [
            ...msgs,
            {
              role: 'assistant',
              content: res.reply,
              citations: res.citations,
            },
          ]);
          if (res.suggestedQuestions && res.suggestedQuestions.length > 0) {
            this.suggestedQuestions.set(res.suggestedQuestions);
          }
        },
        error: (err: unknown) => {
          this.isChatSending.set(false);
          this.chatError.set(
            err instanceof ApiError ? err.friendlyMessage : 'Could not get an answer right now. Please try again.',
          );
        },
      });
  }

  onChatKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      this.sendChatMessage();
    }
  }

  // Admin Form Methods
  private populateEditForm(p: ProductResponse): void {
    this.editForm.controls.productName.setValue(p.productName || '');
    this.editForm.controls.category.setValue(p.category || '');

    // Reset FormArrays
    this.ingredientsFormArray.clear();
    (p.ingredients || []).forEach((ing: Ingredient) => {
      this.ingredientsFormArray.push(
        new FormGroup({
          name: new FormControl(ing.name, { nonNullable: true, validators: [Validators.required] }),
          quantity: new FormControl(ing.quantity || ''),
          percentage: new FormControl(ing.percentage ?? null),
          orderIndex: new FormControl(ing.orderIndex ?? null),
        }),
      );
    });

    this.claimsFormArray.clear();
    (p.claims || []).forEach((c: Claim) => {
      this.claimsFormArray.push(
        new FormGroup({
          text: new FormControl(c.text, { nonNullable: true, validators: [Validators.required] }),
          category: new FormControl(c.category || 'GENERAL'),
        }),
      );
    });

    const comp = p.composition || {};
    this.editForm.controls.composition.patchValue({
      servingSize: comp.servingSize || '',
      energyKcal: comp.energyKcal ?? null,
      totalFatG: comp.totalFatG ?? null,
      saturatedFatG: comp.saturatedFatG ?? null,
      transFatG: comp.transFatG ?? null,
      carbohydratesG: comp.carbohydratesG ?? null,
      totalSugarG: comp.totalSugarG ?? null,
      addedSugarG: comp.addedSugarG ?? null,
      fibreG: comp.fibreG ?? null,
      proteinG: comp.proteinG ?? null,
      sodiumMg: comp.sodiumMg ?? null,
    });
  }

  addIngredientRow(): void {
    this.ingredientsFormArray.push(
      new FormGroup({
        name: new FormControl('', [Validators.required]),
        quantity: new FormControl(''),
        percentage: new FormControl<number | null>(null),
        orderIndex: new FormControl<number | null>(this.ingredientsFormArray.length + 1),
      }),
    );
  }

  removeIngredientRow(idx: number): void {
    this.ingredientsFormArray.removeAt(idx);
  }

  moveIngredient(idx: number, delta: number): void {
    const targetIdx = idx + delta;
    if (targetIdx < 0 || targetIdx >= this.ingredientsFormArray.length) return;
    const item = this.ingredientsFormArray.at(idx);
    this.ingredientsFormArray.removeAt(idx);
    this.ingredientsFormArray.insert(targetIdx, item);
  }

  addClaimRow(): void {
    this.claimsFormArray.push(
      new FormGroup({
        text: new FormControl('', [Validators.required]),
        category: new FormControl('GENERAL'),
      }),
    );
  }

  removeClaimRow(idx: number): void {
    this.claimsFormArray.removeAt(idx);
  }

  onSaveAdminEdit(): void {
    const p = this.product();
    if (!p) return;

    if (this.editForm.invalid) {
      this.editForm.markAllAsTouched();
      return;
    }

    const formValues = this.editForm.getRawValue();
    const patchPayload = computeProductPatch(p, {
      productName: formValues.productName,
      category: formValues.category,
      ingredients: formValues.ingredients as Ingredient[],
      claims: formValues.claims as Claim[],
      composition: formValues.composition as Composition,
    });

    if (!patchPayload) {
      this.toast.info('No changes were made to save');
      return;
    }

    if (!p.id) return;
    this.isSavingEdit.set(true);
    this.adminEditServerError.set(null);

    this.productService.patchProduct(p.id, patchPayload).subscribe({
      next: (updatedProduct) => {
        this.isSavingEdit.set(false);
        this.productService.product.set(updatedProduct);
        // Clear cached AI report since edit invalidates it
        this.productService.report.set(null);
        this.toast.success('Product updated successfully. Prior AI report invalidated.');
      },
      error: (err: unknown) => {
        this.isSavingEdit.set(false);
        if (err instanceof ApiError) {
          if (err.status === 409) {
            this.adminEditServerError.set('Conflict: Another product with identical content already exists.');
          } else {
            this.adminEditServerError.set(err.friendlyMessage);
          }
        } else {
          this.adminEditServerError.set('Failed to save changes. Please try again.');
        }
      },
    });
  }

  onConfirmDelete(): void {
    const p = this.product();
    if (!p || !p.id) return;

    this.showDeleteConfirm.set(false);

    this.productService.deleteProduct(p.id).subscribe({
      next: () => {
        this.toast.success('Product deleted successfully');
        this.router.navigate(['/scan']);
      },
      error: (err: unknown) => {
        this.toast.error(err instanceof ApiError ? err.friendlyMessage : 'Failed to delete product');
      },
    });
  }
}
