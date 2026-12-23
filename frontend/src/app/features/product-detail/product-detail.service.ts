import { Injectable, inject, signal } from '@angular/core';
import { ProductsApiService } from '../../api/products-api.service';
import {
  AiReportResponse,
  PersonalizedInsightsResponse,
  ProductAlternativesResponse,
  ProductInsights,
  ProductResponse,
  ProductUpdateRequest,
} from '../../core/models/product.model';
import { ApiError } from '../../core/models/api-error.model';

@Injectable()
export class ProductDetailService {
  private readonly productsApi = inject(ProductsApiService);

  // Section 1: Product Header & Details
  readonly product = signal<ProductResponse | null>(null);
  readonly isProductLoading = signal<boolean>(false);
  readonly productError = signal<string | null>(null);

  // Section 2: Rule-Based Insights (Allergens, Additives, Hidden Sugars, Diet Tags)
  readonly insights = signal<ProductInsights | null>(null);
  readonly isInsightsLoading = signal<boolean>(false);
  readonly insightsError = signal<string | null>(null);

  // Section 3: Personalized Safety Verdict
  readonly personalized = signal<PersonalizedInsightsResponse | null>(null);
  readonly isPersonalizedLoading = signal<boolean>(false);
  readonly personalizedError = signal<string | null>(null);

  // Section 4: AI Transparency Report
  readonly report = signal<AiReportResponse | null>(null);
  readonly isReportLoading = signal<boolean>(false);
  readonly isReportGenerating = signal<boolean>(false);
  readonly reportError = signal<string | null>(null);

  // Section 5: Alternatives
  readonly alternatives = signal<ProductAlternativesResponse | null>(null);
  readonly isAlternativesLoading = signal<boolean>(false);
  readonly alternativesError = signal<string | null>(null);

  loadAllSections(productId: number): void {
    this.loadProduct(productId);
    this.loadInsights(productId);
    this.loadPersonalized(productId);
    this.loadReport(productId);
  }

  loadProduct(id: number): void {
    this.isProductLoading.set(true);
    this.productError.set(null);
    this.productsApi.getProductById(id).subscribe({
      next: (res) => {
        this.product.set(res);
        this.isProductLoading.set(false);
      },
      error: (err: unknown) => {
        this.isProductLoading.set(false);
        this.productError.set(err instanceof ApiError ? err.friendlyMessage : 'Failed to load product details');
      },
    });
  }

  loadInsights(id: number): void {
    this.isInsightsLoading.set(true);
    this.insightsError.set(null);
    this.productsApi.getProductInsights(id).subscribe({
      next: (res) => {
        this.insights.set(res);
        this.isInsightsLoading.set(false);
      },
      error: (err: unknown) => {
        this.isInsightsLoading.set(false);
        this.insightsError.set(err instanceof ApiError ? err.friendlyMessage : 'Failed to load insights');
      },
    });
  }

  loadPersonalized(id: number): void {
    this.isPersonalizedLoading.set(true);
    this.personalizedError.set(null);
    this.productsApi.getPersonalizedInsights(id).subscribe({
      next: (res) => {
        this.personalized.set(res);
        this.isPersonalizedLoading.set(false);
      },
      error: (err: unknown) => {
        this.isPersonalizedLoading.set(false);
        this.personalizedError.set(err instanceof ApiError ? err.friendlyMessage : 'Failed to load personalized verdict');
      },
    });
  }

  loadReport(productId: number): void {
    this.isReportLoading.set(true);
    this.reportError.set(null);
    this.productsApi.getReport(productId).subscribe({
      next: (res) => {
        this.report.set(res);
        this.isReportLoading.set(false);
      },
      error: (err: unknown) => {
        this.isReportLoading.set(false);
        if (err instanceof ApiError && err.status === 404) {
          // 404 means no report generated yet - not an error
          this.report.set(null);
          this.reportError.set(null);
        } else {
          this.reportError.set(err instanceof ApiError ? err.friendlyMessage : 'Failed to load report');
        }
      },
    });
  }

  generateReport(productId: number, force = false): void {
    this.isReportGenerating.set(true);
    this.reportError.set(null);
    this.productsApi.generateReport(productId, force).subscribe({
      next: (res) => {
        this.report.set(res);
        this.isReportGenerating.set(false);
      },
      error: (err: unknown) => {
        this.isReportGenerating.set(false);
        this.reportError.set(err instanceof ApiError ? err.friendlyMessage : 'AI report generation failed. Please try again.');
      },
    });
  }

  loadAlternatives(productId: number): void {
    this.isAlternativesLoading.set(true);
    this.alternativesError.set(null);
    this.productsApi.getAlternatives(productId, 5).subscribe({
      next: (res) => {
        this.alternatives.set(res);
        this.isAlternativesLoading.set(false);
      },
      error: (err: unknown) => {
        this.isAlternativesLoading.set(false);
        this.alternativesError.set(err instanceof ApiError ? err.friendlyMessage : 'Failed to load alternatives');
      },
    });
  }

  patchProduct(id: number, request: ProductUpdateRequest) {
    return this.productsApi.updateProduct(id, request);
  }

  deleteProduct(id: number) {
    return this.productsApi.deleteProduct(id);
  }
}
