import { components } from '../../api/generated/schema';
import { NormalizedNutrition, NutritionScore } from './product.model';

export type ProductComparisonItem = components['schemas']['ProductComparisonItem'] & {
  id: number;
  name: string;
  normalizedNutrition?: NormalizedNutrition | null;
  perServingNutrition?: PerServingNutrition | null;
  nutritionScore?: NutritionScore | null;
  allergens?: string[];
  additiveCount?: number;
  hiddenSugars?: string[];
  addedSugarTerms?: string[];
  novaClass?: number | null;
  healthScore?: number | null;
};

export type ProductComparisonResponse = components['schemas']['ProductComparisonResponse'] & {
  products: ProductComparisonItem[];
  winners: Record<string, number[]>;
  overallRanking: number[];
};

export type PerServingNutrition = components['schemas']['PerServingNutrition'];
export type { NutritionScore };

export interface ProductSummary {
  id: number;
  productName: string;
  inputType: 'IMAGE' | 'BARCODE' | 'URL';
  barcode?: string | null;
  createdAt: string;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
