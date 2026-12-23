import { describe, expect, it } from 'vitest';
import { FormControl, FormGroup } from '@angular/forms';
import {
  compositionSugarValidator,
  computeProductPatch,
  ingredientSumValidator,
  nonNegativeNutrientValidator,
} from './product-edit.util';
import { ProductResponse } from '../models/product.model';

describe('ProductEditUtil', () => {
  describe('ingredientSumValidator', () => {
    const validator = ingredientSumValidator();

    it('should pass when total percentage is <= 100', () => {
      const control = new FormControl([
        { name: 'Oats', percentage: 60 },
        { name: 'Honey', percentage: 20 },
      ]);
      expect(validator(control)).toBeNull();
    });

    it('should fail when total percentage exceeds 100', () => {
      const control = new FormControl([
        { name: 'Sugar', percentage: 60 },
        { name: 'Flour', percentage: 50 },
      ]);
      const res = validator(control);
      expect(res).not.toBeNull();
      expect(res?.['percentageSumExceeded']).toBeDefined();
    });

    it('should fail when an individual percentage is invalid (< 0 or > 100)', () => {
      const control = new FormControl([{ name: 'Salt', percentage: -5 }]);
      expect(validator(control)?.['invalidPercentage']).toBeDefined();

      const control2 = new FormControl([{ name: 'Water', percentage: 110 }]);
      expect(validator(control2)?.['invalidPercentage']).toBeDefined();
    });
  });

  describe('compositionSugarValidator', () => {
    const validator = compositionSugarValidator();

    it('should pass when added sugar is less than or equal to total sugar', () => {
      const group = new FormGroup({
        totalSugarG: new FormControl(10),
        addedSugarG: new FormControl(5),
      });
      expect(validator(group)).toBeNull();

      const groupEqual = new FormGroup({
        totalSugarG: new FormControl(10),
        addedSugarG: new FormControl(10),
      });
      expect(validator(groupEqual)).toBeNull();
    });

    it('should fail when added sugar exceeds total sugar', () => {
      const group = new FormGroup({
        totalSugarG: new FormControl(5),
        addedSugarG: new FormControl(12),
      });
      const res = validator(group);
      expect(res).not.toBeNull();
      expect(res?.['addedSugarExceedsTotal']).toBeDefined();
    });

    it('should pass when values are null or undefined', () => {
      const group = new FormGroup({
        totalSugarG: new FormControl(null),
        addedSugarG: new FormControl(null),
      });
      expect(validator(group)).toBeNull();
    });
  });

  describe('nonNegativeNutrientValidator', () => {
    it('should pass for positive numbers, zero, or null', () => {
      expect(nonNegativeNutrientValidator(new FormControl(0))).toBeNull();
      expect(nonNegativeNutrientValidator(new FormControl(15.5))).toBeNull();
      expect(nonNegativeNutrientValidator(new FormControl(null))).toBeNull();
      expect(nonNegativeNutrientValidator(new FormControl(''))).toBeNull();
    });

    it('should fail for negative numbers', () => {
      const res = nonNegativeNutrientValidator(new FormControl(-1));
      expect(res).not.toBeNull();
      expect(res?.['nonNegative']).toBeDefined();
    });
  });

  describe('computeProductPatch', () => {
    const baseProduct: ProductResponse = {
      id: 1,
      productName: 'Original Granola',
      inputType: 'BARCODE',
      category: 'cereal',
      ingredients: [{ name: 'Oats', percentage: 80, orderIndex: 0 }],
      claims: [{ text: 'High in fibre', category: 'FIBRE' }],
      composition: { energyKcal: 350, totalFatG: 5, totalSugarG: 10 },
      dataCompleteness: { status: 'COMPLETE', missingFields: [] },
      createdAt: '2026-01-01T00:00:00Z',
      updatedAt: '2026-01-01T00:00:00Z',
    };

    it('should return null when nothing changed', () => {
      const patch = computeProductPatch(baseProduct, {
        productName: 'Original Granola',
        category: 'cereal',
        ingredients: [{ name: 'Oats', percentage: 80, orderIndex: 0 }],
        claims: [{ text: 'High in fibre', category: 'FIBRE' }],
        composition: { energyKcal: 350, totalFatG: 5, totalSugarG: 10 },
      });
      expect(patch).toBeNull();
    });

    it('should emit only changed fields (e.g. name only)', () => {
      const patch = computeProductPatch(baseProduct, {
        productName: 'Updated Granola',
        category: 'cereal',
        ingredients: [{ name: 'Oats', percentage: 80, orderIndex: 0 }],
        claims: [{ text: 'High in fibre', category: 'FIBRE' }],
        composition: { energyKcal: 350, totalFatG: 5, totalSugarG: 10 },
      });
      expect(patch).toEqual({
        productName: 'Updated Granola',
      });
    });

    it('should emit updated composition when nutrition is edited', () => {
      const patch = computeProductPatch(baseProduct, {
        productName: 'Original Granola',
        category: 'cereal',
        ingredients: [{ name: 'Oats', percentage: 80, orderIndex: 0 }],
        claims: [{ text: 'High in fibre', category: 'FIBRE' }],
        composition: { energyKcal: 400, totalFatG: 5, totalSugarG: 10 },
      });
      expect(patch).toEqual({
        composition: { energyKcal: 400, totalFatG: 5, totalSugarG: 10 },
      });
    });

    it('should emit updated ingredients when ingredients are modified', () => {
      const patch = computeProductPatch(baseProduct, {
        productName: 'Original Granola',
        category: 'cereal',
        ingredients: [
          { name: 'Oats', percentage: 80, orderIndex: 0 },
          { name: 'Honey', percentage: 10, orderIndex: 1 },
        ],
        claims: [{ text: 'High in fibre', category: 'FIBRE' }],
        composition: { energyKcal: 350, totalFatG: 5, totalSugarG: 10 },
      });
      expect(patch?.ingredients?.length).toBe(2);
      expect(patch?.productName).toBeUndefined();
    });
  });
});
