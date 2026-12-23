import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { BehaviorSubject, of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { CompareComponent } from './compare.component';
import { ProductsApiService } from '../../api/products-api.service';
import { UsersApiService } from '../../api/users-api.service';
import { ProductComparisonResponse } from '../../core/models/compare.model';
import { ApiError } from '../../core/models/api-error.model';

describe('CompareComponent', () => {
  let component: CompareComponent;
  let fixture: ComponentFixture<CompareComponent>;
  let router: Router;

  let productsApiMock: {
    compareProducts: ReturnType<typeof vi.fn>;
    searchProducts: ReturnType<typeof vi.fn>;
  };

  let usersApiMock: {
    getUserScans: ReturnType<typeof vi.fn>;
  };

  const queryParamsSubject = new BehaviorSubject(convertToParamMap({ ids: '10,20' }));

  const dummyComparison: ProductComparisonResponse = {
    products: [
      {
        id: 10,
        name: 'Whole Grain Cereal',
        normalizedNutrition: {
          energyKcal: 360,
          proteinG: 12,
          carbohydratesG: 65,
          totalSugarG: 5, // Winner (lowest sugar)
          addedSugarG: 2,
          totalFatG: 3,
          saturatedFatG: 0.5,
          transFatG: 0,
          fibreG: 8, // Winner (highest fibre)
          sodiumMg: 100,
        },
        nutritionScore: { score: 85, contributingFactors: ['High fibre bonus (+10)'], confidence: 'HIGH' },
        allergens: ['Gluten'],
        additiveCount: 0,
        hiddenSugars: [],
        novaClass: 2,
        healthScore: 88,
      },
      {
        id: 20,
        name: 'Sugary Flakes',
        normalizedNutrition: {
          energyKcal: 390,
          proteinG: 6,
          carbohydratesG: 80,
          totalSugarG: 25,
          addedSugarG: 22,
          totalFatG: 1,
          saturatedFatG: 0.2, // Winner (lowest sat fat)
          transFatG: 0,
          fibreG: 2,
          sodiumMg: 350,
        },
        nutritionScore: { score: 45, contributingFactors: ['High sugar penalty (-20)'], confidence: 'MEDIUM', missingNutrients: ['fibre'] },
        allergens: [],
        additiveCount: 3,
        hiddenSugars: ['Corn Syrup', 'Maltodextrin'],
        novaClass: 4,
        healthScore: 40,
      },
    ],
    winners: {
      sugar: [10],
      satFat: [20],
      fibre: [10],
      transFat: [10, 20], // Tie! Both products have 0g trans fat
    },
    overallRanking: [10, 20],
  };

  beforeEach(async () => {
    productsApiMock = {
      compareProducts: vi.fn().mockReturnValue(of(dummyComparison)),
      searchProducts: vi.fn().mockReturnValue(of({ content: [] })),
    };

    usersApiMock = {
      getUserScans: vi.fn().mockReturnValue(of({ content: [] })),
    };

    await TestBed.configureTestingModule({
      imports: [CompareComponent],
      providers: [
        provideRouter([]),
        { provide: ProductsApiService, useValue: productsApiMock },
        { provide: UsersApiService, useValue: usersApiMock },
        {
          provide: ActivatedRoute,
          useValue: {
            queryParamMap: queryParamsSubject.asObservable().pipe(),
            snapshot: { queryParams: { ids: '10,20' } },
          },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(CompareComponent);
    component = fixture.componentInstance;
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate');
    fixture.detectChanges();
  });

  describe('Query param parsing and comparison loading', () => {
    it('should parse valid IDs and fetch comparison matrix', () => {
      expect(component.selectedProductIds()).toEqual([10, 20]);
      expect(productsApiMock.compareProducts).toHaveBeenCalledWith([10, 20]);
      expect(component.comparison()).toEqual(dummyComparison);
    });

    it('should parse IDs, filter out negatives, non-digits, and deduplicate', () => {
      const parsed = component.parseIds('10, -5, foo, 20, 10, 30');
      expect(parsed).toEqual([10, 20, 30]);
    });

    it('should show error state when comparison endpoint returns 404', () => {
      const notFoundErr = new ApiError(404, 'NOT_FOUND', 'Product not found', 'Not found');
      productsApiMock.compareProducts.mockReturnValue(throwError(() => notFoundErr));

      component.fetchComparison([10, 999]);

      expect(component.errorMessage()).toContain('could not be found');
    });
  });

  describe('Winner highlighting, ties, and null handling', () => {
    it('should detect single winner correctly', () => {
      // Sugar winner is product 10
      expect(component.isWinner('sugar', 10, 5)).toBe(true);
      expect(component.isWinner('sugar', 20, 25)).toBe(false);
    });

    it('should handle ties by highlighting both products', () => {
      // Trans fat is tied between product 10 and 20
      expect(component.isWinner('transFat', 10, 0)).toBe(true);
      expect(component.isWinner('transFat', 20, 0)).toBe(true);
    });

    it('should never highlight null or undefined values as winners', () => {
      expect(component.isWinner('sugar', 10, null)).toBe(false);
      expect(component.isWinner('sugar', 10, undefined)).toBe(false);
      expect(component.isWinner('unknownKey', 10, 5)).toBe(false);
    });

    it('should display confidence badges for each product nutrition score', () => {
      const el = fixture.nativeElement as HTMLElement;
      const badges = el.querySelectorAll('[data-testid="nutrition-confidence-badge"]');
      expect(badges.length).toBe(2);
      expect(badges[0].textContent).toContain('HIGH');
      expect(badges[1].textContent).toContain('MEDIUM');
      expect(badges[1].getAttribute('title')).toContain('Missing: fibre');
    });
  });

  describe('Product picker and URL synchronization', () => {
    it('should add product ID and update router query params', () => {
      component.addProductId(30);

      expect(router.navigate).toHaveBeenCalledWith([], {
        relativeTo: expect.anything(),
        queryParams: { ids: '10,20,30' },
      });
    });

    it('should not add duplicate product ID or exceed 4 products', () => {
      // Duplicate ID 10
      component.addProductId(10);
      expect(router.navigate).not.toHaveBeenCalled();

      // Exceed 4 products
      component.selectedProductIds.set([1, 2, 3, 4]);
      component.addProductId(5);
      expect(router.navigate).not.toHaveBeenCalled();
    });

    it('should remove product ID and update router query params', () => {
      component.removeProductId(20);

      expect(router.navigate).toHaveBeenCalledWith([], {
        relativeTo: expect.anything(),
        queryParams: { ids: '10' },
      });
    });

    it('should clear all products', () => {
      component.clearAllProducts();

      expect(router.navigate).toHaveBeenCalledWith([], {
        relativeTo: expect.anything(),
        queryParams: {},
      });
    });
  });
});
