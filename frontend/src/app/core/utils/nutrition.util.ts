import { Composition } from '../models/product.model';

export type NutritionBasisMode = 'PER_100G' | 'PER_SERVING';

export function parseServingSizeGrams(servingSize: string | null | undefined): number | null {
  if (!servingSize) return null;
  const match = servingSize.match(/(\d+(?:\.\d+)?)\s*(?:g|ml)\b/i);
  if (match) {
    const parsed = parseFloat(match[1]);
    return Number.isFinite(parsed) && parsed > 0 ? parsed : null;
  }
  return null;
}

export function isBasisPer100gDeclared(composition: Composition | null | undefined): boolean {
  if (!composition) return false;
  const basis = composition.additionalNutrients?.['basis']?.toLowerCase();
  if (basis === 'per 100g' || basis === '100g') return true;
  const serving = composition.servingSize?.toLowerCase()?.trim();
  return serving === '100g' || serving === '100ml';
}

export function canShowPer100g(composition: Composition | null | undefined): boolean {
  if (!composition) return false;
  if (isBasisPer100gDeclared(composition)) return true;
  const grams = parseServingSizeGrams(composition.servingSize);
  return grams !== null && grams > 0;
}

export function canShowPerServing(composition: Composition | null | undefined): boolean {
  if (!composition) return false;
  if (composition.servingSize && composition.servingSize.trim().length > 0) return true;
  return !isBasisPer100gDeclared(composition);
}

export function formatNutrientValue(
  value: number | null | undefined,
  unit = 'g',
): string {
  if (value === null || value === undefined) {
    return 'not declared';
  }
  return `${value} ${unit}`;
}

export function getScaledNutrient(
  value: number | null | undefined,
  mode: NutritionBasisMode,
  composition: Composition | null | undefined,
): number | null {
  if (value === null || value === undefined) return null;
  if (!composition) return value;

  const isOriginal100g = isBasisPer100gDeclared(composition);
  const servingGrams = parseServingSizeGrams(composition.servingSize);

  if (mode === 'PER_100G') {
    if (isOriginal100g) return value;
    if (servingGrams && servingGrams > 0) {
      const per100 = (value / servingGrams) * 100;
      return Math.round(per100 * 10) / 10;
    }
    return value;
  } else {
    // PER_SERVING
    if (!isOriginal100g) return value;
    if (servingGrams && servingGrams > 0) {
      const perServing = (value * servingGrams) / 100;
      return Math.round(perServing * 10) / 10;
    }
    return value;
  }
}
