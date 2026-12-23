import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router } from '@angular/router';
import { Subject, of } from 'rxjs';
import { signal } from '@angular/core';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ProductDetailComponent } from './product-detail.component';
import { ProductsApiService } from '../../api/products-api.service';
import { AuthService } from '../../core/services/auth.service';
import { ToastService } from '../../core/services/toast.service';
import {
  AiReportResponse,
  PersonalizedInsightsResponse,
  ProductAlternativesResponse,
  ProductInsights,
  ProductResponse,
} from '../../core/models/product.model';

describe('ProductDetailComponent', () => {
  let component: ProductDetailComponent;
  let fixture: ComponentFixture<ProductDetailComponent>;

  let productsApiMock: {
    getProductById: ReturnType<typeof vi.fn>;
    getProductInsights: ReturnType<typeof vi.fn>;
    getPersonalizedInsights: ReturnType<typeof vi.fn>;
    getReport: ReturnType<typeof vi.fn>;
    generateReport: ReturnType<typeof vi.fn>;
    getAlternatives: ReturnType<typeof vi.fn>;
    updateProduct: ReturnType<typeof vi.fn>;
    deleteProduct: ReturnType<typeof vi.fn>;
    processBarcode: ReturnType<typeof vi.fn>;
    supplementProductLabelImages: ReturnType<typeof vi.fn>;
    chatAboutProduct: ReturnType<typeof vi.fn>;
  };

  let authServiceMock: {
    role: ReturnType<typeof signal<'USER' | 'ADMIN' | null>>;
  };

  let toastMock: {
    success: ReturnType<typeof vi.fn>;
    info: ReturnType<typeof vi.fn>;
    error: ReturnType<typeof vi.fn>;
  };

  let routerMock: {
    navigate: ReturnType<typeof vi.fn>;
  };

  const dummyProduct: ProductResponse = {
    id: 10,
    productName: 'Nutty Muesli',
    inputType: 'BARCODE',
    barcode: '3017620422003',
    category: 'Breakfast Cereals',
    dataCompleteness: { status: 'COMPLETE', missingFields: [] },
    ingredients: [
      { name: 'Rolled Oats', percentage: 70, orderIndex: 0 },
      { name: 'Hazelnuts', percentage: 15, orderIndex: 1 },
      { name: 'Honey', percentage: 15, orderIndex: 2 },
    ],
    composition: {
      servingSize: '45g',
      energyKcal: 380,
      totalFatG: 8,
      saturatedFatG: 1.5,
      carbohydratesG: 65,
      totalSugarG: 14,
      addedSugarG: 8,
      fibreG: 7,
      proteinG: 10,
      sodiumMg: 15,
      additionalNutrients: { basis: 'per 100g' },
    },
    createdAt: '2026-01-01T12:00:00Z',
    updatedAt: '2026-01-01T12:00:00Z',
    claims: [{ text: 'High in fibre', category: 'FIBRE' }],
  };

  const dummyInsights: ProductInsights = {
    allergens: ['Hazelnuts'],
    mayContainAllergens: ['Soy'],
    hiddenSugars: ['Honey'],
    additives: [],
    dietTags: {
      vegan: { value: true, reason: 'Plant based' },
      vegetarian: { value: true, reason: 'Vegetarian ingredients' },
      glutenFree: { value: false, reason: 'Contains oats' },
      dairyFree: { value: true, reason: 'No dairy ingredients' },
      keto: { value: false, reason: 'High carbohydrate content' },
    },
  };

  const dummyPersonalized: PersonalizedInsightsResponse = {
    verdict: 'SAFE',
    reasons: [{ type: 'ALLERGEN', severity: 'INFO', message: 'No profile allergens detected.' }],
    matchedAllergens: [],
    mayContainMatches: [],
    dietConflicts: [],
    disclaimer: 'Informational only, not medical advice.',
  };

  const dummyReport: AiReportResponse = {
    id: 1,
    productId: 10,
    healthScore: 84,
    novaClass: 3,
    cached: false,
    claimVerdicts: [
      {
        claimText: 'High in fibre',
        verdict: 'VERIFIED',
        reasoning: 'Contains 7g fibre per 100g, exceeding the 6g legal threshold.',
      },
    ],
    redFlags: [],
    transparencySummary: 'Clear label disclosure with wholesome ingredients.',
    generatedAt: '2026-01-01T12:05:00Z',
  };

  const dummyAlternatives: ProductAlternativesResponse = {
    originalProductId: 10,
    message: undefined,
    alternatives: [
      {
        id: 15,
        productName: 'Organic Berry Muesli',
        source: 'LOCAL_CATALOG',
        nutritionScore: 92,
        scoreDifference: 8,
        reasons: ['45% less sugar per 100g', '2g more fibre per 100g'],
      },
    ],
  };

  beforeEach(async () => {
    productsApiMock = {
      getProductById: vi.fn().mockReturnValue(of(dummyProduct)),
      getProductInsights: vi.fn().mockReturnValue(of(dummyInsights)),
      getPersonalizedInsights: vi.fn().mockReturnValue(of(dummyPersonalized)),
      getReport: vi.fn().mockReturnValue(of(dummyReport)),
      generateReport: vi.fn().mockReturnValue(of(dummyReport)),
      getAlternatives: vi.fn().mockReturnValue(of(dummyAlternatives)),
      updateProduct: vi.fn().mockReturnValue(of(dummyProduct)),
      deleteProduct: vi.fn().mockReturnValue(of(void 0)),
      processBarcode: vi.fn(),
      supplementProductLabelImages: vi.fn(),
      chatAboutProduct: vi.fn(),
    };

    authServiceMock = {
      role: signal<'USER' | 'ADMIN' | null>('USER'),
    };

    toastMock = {
      success: vi.fn(),
      info: vi.fn(),
      error: vi.fn(),
    };

    routerMock = {
      navigate: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [ProductDetailComponent],
      providers: [
        { provide: ProductsApiService, useValue: productsApiMock },
        { provide: AuthService, useValue: authServiceMock },
        { provide: ToastService, useValue: toastMock },
        { provide: Router, useValue: routerMock },
        {
          provide: ActivatedRoute,
          useValue: {
            paramMap: of({
              get: (key: string) => (key === 'id' ? '10' : null),
            }),
          },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ProductDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create and load all sections on init', () => {
    expect(component).toBeTruthy();
    expect(productsApiMock.getProductById).toHaveBeenCalledWith(10);
    expect(productsApiMock.getProductInsights).toHaveBeenCalledWith(10);
    expect(productsApiMock.getPersonalizedInsights).toHaveBeenCalledWith(10);
    expect(productsApiMock.getReport).toHaveBeenCalledWith(10);
  });

  it('should render product header details', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Nutty Muesli');
    expect(compiled.textContent).toContain('3017620422003');
    expect(compiled.textContent).toContain('Breakfast Cereals');
  });

  it('should not show admin controls if user is not admin', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).not.toContain('ADMIN MODE');
    expect(compiled.textContent).not.toContain('Edit Product Metadata');
  });

  it('should show admin controls when user is admin', () => {
    authServiceMock.role.set('ADMIN');
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('ADMIN MODE');
    expect(compiled.textContent).toContain('Delete Product');
    expect(compiled.textContent).toContain('Edit Product Metadata');
  });

  it('should patch only changed fields on admin form submit', () => {
    authServiceMock.role.set('ADMIN');
    fixture.detectChanges();

    // Modify only product name
    component.editForm.controls.productName.setValue('Nutty Muesli Deluxe');

    component.onSaveAdminEdit();

    expect(productsApiMock.updateProduct).toHaveBeenCalledWith(10, {
      productName: 'Nutty Muesli Deluxe',
    });
    expect(toastMock.success).toHaveBeenCalledWith(expect.stringContaining('updated'));
  });

  it('should render data source attribution when attribution is present', () => {
    productsApiMock.getProductById.mockReturnValue(
      of({
        ...dummyProduct,
        dataSource: 'Open Food Facts',
        attribution: 'Open Food Facts (ODbL)',
      })
    );
    component.reloadAll();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const attrEl = compiled.querySelector('[data-testid="data-source-attribution"]');
    expect(attrEl).toBeTruthy();
    expect(attrEl?.textContent).toContain('Data source:');
    expect(attrEl?.textContent).toContain('Open Food Facts (ODbL)');
    const link = attrEl?.querySelector('a');
    expect(link?.getAttribute('href')).toBe('https://world.openfoodfacts.org/product/3017620422003');
  });

  it('should render AI estimate label, deterministic score, and disclaimer in report section', () => {
    productsApiMock.getReport.mockReturnValue(
      of({
        ...dummyReport,
        disclaimer: 'AI-generated, informational only, not medical advice.',
        deterministicNutritionScore: {
          score: 78,
          confidence: 'HIGH',
          missingNutrients: [],
        },
      })
    );
    component.reloadAll();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('AI estimate');
    expect(compiled.textContent).toContain('Deterministic Score');
    const disclaimerEl = compiled.querySelector('[data-testid="ai-report-disclaimer"]');
    expect(disclaimerEl).toBeTruthy();
    expect(disclaimerEl?.textContent).toContain('AI-generated, informational only, not medical advice.');
  });

  it('should render throttling notice when report regeneration is throttled', () => {
    productsApiMock.getReport.mockReturnValue(
      of({
        ...dummyReport,
        regenerationThrottled: true,
      })
    );
    component.reloadAll();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Report regeneration is limited to once every 10 minutes per product');
  });

  it('should populate admin edit form once product loads asynchronously', () => {
    const asyncProduct$ = new Subject<ProductResponse>();
    productsApiMock.getProductById.mockReturnValue(asyncProduct$.asObservable());

    authServiceMock.role.set('ADMIN');
    component.productService.product.set(null);
    component.editForm.reset();
    component.ingredientsFormArray.clear();
    component.claimsFormArray.clear();

    component.productService.loadProduct(10);
    fixture.detectChanges();
    expect(component.editForm.controls.productName.value).toBe('');

    asyncProduct$.next(dummyProduct);
    fixture.detectChanges();

    expect(component.editForm.controls.productName.value).toBe('Nutty Muesli');
    expect(component.editForm.controls.category.value).toBe('Breakfast Cereals');
    expect(component.ingredientsFormArray.length).toBe(3);
    expect(component.claimsFormArray.length).toBe(1);
    expect(component.editForm.controls.composition.controls.energyKcal.value).toBe(380);
  });

  it('should highlight compound ingredient names for allergens, additives, and hidden sugars without plant-milk false positives', () => {
    productsApiMock.getProductById.mockReturnValue(
      of({
        ...dummyProduct,
        ingredients: [
          { name: 'Skim Milk Powder', orderIndex: 0 },
          { name: 'Coconut Milk', orderIndex: 1 },
          { name: 'Emulsifier (E322)', orderIndex: 2 },
          { name: 'Corn Maltodextrin', orderIndex: 3 },
        ],
      }),
    );
    productsApiMock.getProductInsights.mockReturnValue(
      of({
        ...dummyInsights,
        allergens: ['Milk'],
        mayContainAllergens: [],
        hiddenSugars: ['Maltodextrin'],
        additives: [{ code: 'E322', name: 'Lecithins', function: 'Emulsifier', concern: 'LOW' }],
      }),
    );

    component.reloadAll();
    fixture.detectChanges();

    const chips = component.ingredientsWithInsights();
    expect(chips[0].type).toBe('ALLERGEN');
    expect(chips[1].type).toBe('STANDARD');
    expect(chips[2].type).toBe('ADDITIVE');
    expect(chips[3].type).toBe('HIDDEN_SUGAR');
  });

  it('should delete product when confirmed', () => {
    component.onConfirmDelete();

    expect(productsApiMock.deleteProduct).toHaveBeenCalledWith(10);
    expect(toastMock.success).toHaveBeenCalledWith(expect.stringContaining('deleted'));
    expect(routerMock.navigate).toHaveBeenCalledWith(['/scan']);
  });

  it('should submit supplemental label photos inline and reload product sections', () => {
    const b1 = new Blob(['back-label'], { type: 'image/jpeg' });
    productsApiMock.supplementProductLabelImages.mockReturnValue(of(dummyProduct));
    component.supplementPhotos.set([
      { id: 'p1', fileName: 'back.jpg', previewUrl: 'blob:p1', blob: b1, sizeLabel: '20 KB' },
    ]);
    component.showSupplementUploader.set(true);

    component.submitSupplementPhotos();

    expect(productsApiMock.supplementProductLabelImages).toHaveBeenCalledWith(10, [b1]);
    expect(toastMock.success).toHaveBeenCalledWith(expect.stringContaining('updated'));
    expect(component.showSupplementUploader()).toBe(false);
    expect(component.supplementPhotos().length).toBe(0);
  });

  it('should send product AI chat message and append assistant reply', () => {
    productsApiMock.chatAboutProduct.mockReturnValue(
      of({
        reply: 'This muesli is mostly whole rolled oats with moderate honey sugar.',
        suggestedQuestions: ['Is this good for breakfast?'],
      }),
    );

    component.sendChatMessage('Explain in simple words');

    expect(productsApiMock.chatAboutProduct).toHaveBeenCalledWith(10, {
      message: 'Explain in simple words',
      history: [],
    });
    expect(component.chatMessages().length).toBe(2);
    expect(component.chatMessages()[1].content).toContain('rolled oats');
    expect(component.suggestedQuestions()).toEqual(['Is this good for breakfast?']);
  });

  it('should render upgrade prompt for legacy cached v1 reports without educationalGuide', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Viewing a previous summary report');
    expect(compiled.textContent).toContain('Upgrade Report');
  });

  it('should render full v2 educational report sections when educationalGuide is present', () => {
    const v2Report: AiReportResponse = {
      ...dummyReport,
      reportVersion: 2,
      claimVerdicts: [
        {
          claimText: '20% EXTRAAA',
          verdict: 'UNVERIFIABLE',
          reasoning: 'No baseline weight comparison provided.',
          whatItImplies: 'Implies extra product compared to a standard pack.',
          evidenceRequired: 'Baseline net weight of the standard pack.',
          labelSupportStatus: 'INSUFFICIENT_DATA',
        },
      ],
      educationalGuide: {
        overview: {
          productName: 'Nutty Muesli',
          category: 'Breakfast Cereals',
          headline: 'Oat-led breakfast mix with moderate honey sweetness.',
          introduction: 'Rolled oats sit first, meaning they likely form the largest share by weight.',
          whatLabelReveals: 'Extracted 3 ingredients and 1 claim.',
          keyTakeaways: [
            { title: 'Whole Grain Lead', detail: 'Oats are listed #1.', tone: 'GOOD' },
          ],
          dataLimitations: [],
        },
        ingredientGuide: {
          orderingRuleExplanation: 'Ingredients are listed from heaviest to lightest at manufacture.',
          firstThreeSpotlight: 'Oats, Hazelnuts, and Honey lead the list.',
          groupedCategoriesNote: 'Different sugar names count together.',
          items: [
            {
              position: 1,
              name: 'Rolled Oats',
              declaredPercentage: 70,
              category: 'Flour & Starches',
              plainEnglishExplanation: 'Flattened whole oat grains.',
              typicalFunction: 'Main base',
              nutritionalSignificance: 'Provides complex carbs and fibre.',
              hiddenSugar: false,
            },
            {
              position: 2,
              name: 'Honey',
              declaredPercentage: null,
              category: 'Sugars & Sweeteners',
              plainEnglishExplanation: 'A sweet syrup contributing free sugars.',
              typicalFunction: 'Sweetness',
              nutritionalSignificance: 'Adds sugar calories.',
              hiddenSugar: true,
            },
          ],
        },
        hiddenIngredients: {
          summary: 'Honey contributes free sugars.',
          groups: [
            {
              category: 'SUGARS',
              label: 'Sugars & Sweeteners',
              whyItMatters: 'All sweeteners add up.',
              items: [{ name: 'Honey', role: 'Sweetener', nutritionalImpact: 'Free sugar', addedSugar: true }],
            },
          ],
        },
        additiveGuide: {
          overview: 'INS/E-numbers identify specific food additives by function.',
          items: [
            {
              code: 'E102',
              insLabel: 'INS 102 / E102',
              name: 'Tartrazine',
              functionalCategory: 'Food Colour',
              concernLevel: 'HIGH',
              source: 'EFSA, FSSAI',
              plainEnglishPurpose: 'Adds yellow colour to foods.',
              roleInThisProduct: 'Provides bright colour.',
              regulatoryAndSafetyContext: 'Evaluated under ADI limits.',
            },
          ],
        },
        nutritionGuide: {
          servingSizeDeclared: null,
          servingSizeGrams: null,
          basisUsed: 'PER_100G',
          isLiquid: false,
          sugarTeaspoonsPer100g: 3.5,
          sugarTeaspoonsPerServing: null,
          servingLimitationNote: 'Serving size is not declared on this label.',
          overview: 'Contains 14g sugars and 7g fibre per 100g.',
          nutrients: [
            {
              key: 'totalSugars',
              label: 'Total Sugars',
              unit: 'g',
              valuePer100g: 14,
              valuePerServing: null,
              band: 'MODERATE',
              benchmarkValue: 50,
              benchmarkLabel: '50 g/day WHO cap',
              benchmarkSource: 'WHO',
              percentOfBenchmarkPer100g: 28,
              percentOfBenchmarkPerServing: null,
              whatItMeans: 'Naturally occurring and added sugars.',
              whyItMatters: 'Excess free sugars add empty energy.',
              productInterpretation: '14g per 100g is moderate.',
            },
          ],
        },
        claimInvestigationNote: 'Claims checked strictly against supplied data.',
        novaGuide: {
          assignedClass: 3,
          headlineReasoning: 'Whole oats combined with honey.',
          supportingIngredients: ['Rolled Oats', 'Honey'],
          whyItMatters: 'Shows processing style.',
          whatNovaDoesAndDoesNotTellYou: 'NOVA is not a medical risk score.',
          groups: [
            { groupNumber: 1, title: 'Unprocessed', shortDescription: 'Whole foods', examples: 'Fruit', currentProduct: false },
            { groupNumber: 2, title: 'Culinary', shortDescription: 'Oils/sugar', examples: 'Oil', currentProduct: false },
            { groupNumber: 3, title: 'Processed', shortDescription: 'Simple mix', examples: 'Bread', currentProduct: true },
            { groupNumber: 4, title: 'Ultra-Processed', shortDescription: 'Industrial', examples: 'Candy', currentProduct: false },
          ],
        },
        scoreGuide: {
          score: 78,
          confidence: 'HIGH',
          isLiquid: false,
          baselinePoints: 70,
          factors: [
            { label: 'Baseline score', pointsDelta: null, impact: 'BASELINE', detail: 'Baseline score: 70 pts' },
            { label: 'High dietary fibre', pointsDelta: 8, impact: 'BONUS', detail: 'High dietary fibre (7.0g/100g >= 6.0g): +8 pts' },
          ],
          missingNutrients: [],
          narrative: 'High fibre lifted this score above baseline.',
          methodologyNote: 'Deterministic per-100g rule engine.',
        },
        takeaways: {
          mostImportantFindings: ['Oats are the first ingredient.'],
          whatToWatchOutFor: ['Moderate sugar content.'],
          claimsToVerifyFurther: [],
          whatToCompareWhenShopping: ['Compare fibre per 100g.'],
          whatYouLearned: ['Check ingredient order from heaviest to lightest.'],
          finalAssessment: 'A solid everyday choice when mindful of portions.',
        },
      },
    };

    productsApiMock.getReport.mockReturnValue(of(v2Report));
    component.reloadAll();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    // Starts on Chapter 01 — The Big Picture with all 7 chapter nav entries visible
    expect(compiled.textContent).toContain('01 — The Big Picture');
    expect(compiled.textContent).toContain('The Big Picture');
    expect(compiled.textContent).toContain('Ingredient Detective');
    expect(compiled.textContent).toContain('Nutrition Decoded');
    expect(compiled.textContent).toContain('The Additive Lab');
    expect(compiled.textContent).toContain('Claim Investigation');
    expect(compiled.textContent).toContain('Processing Explained');
    expect(compiled.textContent).toContain('The Final Verdict');
    expect(compiled.textContent).toContain('Educational Guide v2');
    expect(compiled.textContent).not.toContain('Viewing a previous summary report');
    // Only active chapter stage renders at a time (no endless scroll dump)
    expect(compiled.querySelector('[data-chapter="overview"]')).toBeTruthy();

    // Helper to click a chapter button inside the sidebar nav
    const clickChapter = (label: string) => {
      const btn = Array.from(compiled.querySelectorAll('nav[aria-label="Report chapters sidebar"] button'))
        .find((el) => el.textContent?.includes(label)) as HTMLButtonElement;
      expect(btn).toBeTruthy();
      btn.click();
      fixture.detectChanges();
    };

    clickChapter('Ingredient Detective');
    expect(compiled.querySelector('[data-chapter="ingredients"]')).toBeTruthy();
    expect(compiled.textContent).toContain('Golden Rule · The Weight Hierarchy');

    clickChapter('Nutrition Decoded');
    expect(compiled.querySelector('[data-chapter="nutrition"]')).toBeTruthy();
    expect(compiled.textContent).toContain('~3.5');

    clickChapter('The Additive Lab');
    expect(compiled.querySelector('[data-chapter="additives"]')).toBeTruthy();
    expect(compiled.textContent).toContain('Tartrazine');

    clickChapter('Claim Investigation');
    expect(compiled.querySelector('[data-chapter="claims"]')).toBeTruthy();
    expect(compiled.textContent).toContain('20% EXTRAAA');

    clickChapter('Processing Explained');
    expect(compiled.querySelector('[data-chapter="processing"]')).toBeTruthy();
    expect(compiled.textContent).toContain('Monteiro NOVA System');

    clickChapter('The Final Verdict');
    expect(compiled.querySelector('[data-chapter="verdict"]')).toBeTruthy();
    expect(compiled.textContent).toContain('Score Math & Shopper Takeaways');
  });
});
