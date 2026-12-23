import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';
import {
  Claim,
  Composition,
  Ingredient,
  ProductResponse,
  ProductUpdateRequest,
} from '../models/product.model';

export const CLAIM_CATEGORIES = ['PROTEIN', 'SUGAR', 'FIBRE', 'FAT', 'GENERAL'] as const;

export function ingredientSumValidator(): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const ingredients = control.value as Ingredient[] | undefined;
    if (!Array.isArray(ingredients)) return null;

    let totalPercentage = 0;
    for (const ing of ingredients) {
      if (ing && typeof ing.percentage === 'number' && Number.isFinite(ing.percentage)) {
        if (ing.percentage < 0 || ing.percentage > 100) {
          return { invalidPercentage: 'Ingredient percentages must be between 0 and 100' };
        }
        totalPercentage += ing.percentage;
      }
    }

    if (totalPercentage > 100) {
      return {
        percentageSumExceeded: `Sum of ingredient percentages (${totalPercentage}%) exceeds 100%`,
      };
    }

    return null;
  };
}

export function compositionSugarValidator(): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const totalSugar = control.get('totalSugarG')?.value;
    const addedSugar = control.get('addedSugarG')?.value;

    if (
      totalSugar !== null &&
      totalSugar !== undefined &&
      addedSugar !== null &&
      addedSugar !== undefined &&
      typeof totalSugar === 'number' &&
      typeof addedSugar === 'number'
    ) {
      if (addedSugar > totalSugar) {
        return {
          addedSugarExceedsTotal: 'Added sugar cannot exceed total sugar',
        };
      }
    }
    return null;
  };
}

export function nonNegativeNutrientValidator(control: AbstractControl): ValidationErrors | null {
  const val = control.value;
  if (val === null || val === undefined || val === '') return null;
  const num = Number(val);
  if (Number.isNaN(num) || num < 0) {
    return { nonNegative: 'Nutrient values cannot be negative' };
  }
  return null;
}

function normalizeIngredients(ings: Ingredient[] | null | undefined) {
  return (ings || []).map((i, idx) => ({
    name: (i.name || '').trim(),
    quantity: (i.quantity || '').trim(),
    percentage: i.percentage ?? null,
    orderIndex: i.orderIndex ?? idx,
  }));
}

function normalizeClaims(claims: Claim[] | null | undefined) {
  return (claims || []).map((c) => ({
    text: (c.text || '').trim(),
    category: c.category || 'GENERAL',
  }));
}

function normalizeComposition(comp: Composition | null | undefined) {
  if (!comp) return {};
  return {
    servingSize: (comp.servingSize || '').trim(),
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
  };
}

export function computeProductPatch(
  original: ProductResponse,
  current: {
    productName: string;
    category: string;
    ingredients: Ingredient[];
    claims: Claim[];
    composition: Composition;
  },
): ProductUpdateRequest | null {
  const patch: ProductUpdateRequest = {};
  let hasChanges = false;

  // Name check
  const newName = current.productName.trim();
  if (newName !== (original.productName || '').trim()) {
    patch.productName = newName;
    hasChanges = true;
  }

  // Category check
  const newCategory = current.category.trim();
  if (newCategory !== (original.category || '').trim()) {
    patch.category = newCategory || undefined;
    hasChanges = true;
  }

  // Ingredients check
  const origIngs = JSON.stringify(normalizeIngredients(original.ingredients));
  const currIngs = JSON.stringify(normalizeIngredients(current.ingredients));
  if (origIngs !== currIngs) {
    patch.ingredients = current.ingredients;
    hasChanges = true;
  }

  // Claims check
  const origClaims = JSON.stringify(normalizeClaims(original.claims));
  const currClaims = JSON.stringify(normalizeClaims(current.claims));
  if (origClaims !== currClaims) {
    patch.claims = current.claims;
    hasChanges = true;
  }

  // Composition check
  const origComp = JSON.stringify(normalizeComposition(original.composition));
  const currComp = JSON.stringify(normalizeComposition(current.composition));
  if (origComp !== currComp) {
    patch.composition = {
      ...(original.composition || {}),
      ...current.composition,
    };
    hasChanges = true;
  }

  return hasChanges ? patch : null;
}
