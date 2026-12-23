import { describe, expect, it } from 'vitest';
import {
  canShowPer100g,
  canShowPerServing,
  formatNutrientValue,
  getScaledNutrient,
  isBasisPer100gDeclared,
  parseServingSizeGrams,
} from './nutrition.util';
import { Composition } from '../models/product.model';

describe('NutritionUtil', () => {
  describe('parseServingSizeGrams', () => {
    it('should parse standard gram and ml strings', () => {
      expect(parseServingSizeGrams('30g')).toBe(30);
      expect(parseServingSizeGrams('30 g')).toBe(30);
      expect(parseServingSizeGrams('250ml')).toBe(250);
      expect(parseServingSizeGrams('1 cup (240ml)')).toBe(240);
      expect(parseServingSizeGrams('2 biscuits (20g)')).toBe(20);
      expect(parseServingSizeGrams('15.5 g')).toBe(15.5);
    });

    it('should return null for unparseable or blank serving sizes', () => {
      expect(parseServingSizeGrams(null)).toBeNull();
      expect(parseServingSizeGrams('')).toBeNull();
      expect(parseServingSizeGrams('1 piece')).toBeNull();
    });
  });

  describe('isBasisPer100gDeclared', () => {
    it('should detect per 100g from additionalNutrients', () => {
      const comp: Composition = {
        additionalNutrients: { basis: 'per 100g' },
      };
      expect(isBasisPer100gDeclared(comp)).toBe(true);
    });

    it('should detect per 100g from servingSize of 100g or 100ml', () => {
      expect(isBasisPer100gDeclared({ servingSize: '100g' })).toBe(true);
      expect(isBasisPer100gDeclared({ servingSize: '100ml' })).toBe(true);
      expect(isBasisPer100gDeclared({ servingSize: '30g' })).toBe(false);
    });
  });

  describe('toggle availability (canShowPer100g / canShowPerServing)', () => {
    it('should allow per-100g when basis is 100g or servingSize has grams', () => {
      expect(canShowPer100g({ additionalNutrients: { basis: 'per 100g' } })).toBe(true);
      expect(canShowPer100g({ servingSize: '30g' })).toBe(true);
      expect(canShowPer100g({ servingSize: '1 portion' })).toBe(false);
      expect(canShowPer100g(null)).toBe(false);
    });

    it('should allow per-serving when servingSize is present or basis is not 100g', () => {
      expect(canShowPerServing({ servingSize: '30g' })).toBe(true);
      expect(canShowPerServing({ servingSize: '1 bar' })).toBe(true);
      expect(canShowPerServing(null)).toBe(false);
    });
  });

  describe('formatNutrientValue', () => {
    it('should return "not declared" for null or undefined (never 0)', () => {
      expect(formatNutrientValue(null)).toBe('not declared');
      expect(formatNutrientValue(undefined)).toBe('not declared');
    });

    it('should correctly format 0 and positive numbers', () => {
      expect(formatNutrientValue(0, 'g')).toBe('0 g');
      expect(formatNutrientValue(12.5, 'g')).toBe('12.5 g');
      expect(formatNutrientValue(350, 'kcal')).toBe('350 kcal');
      expect(formatNutrientValue(45, 'mg')).toBe('45 mg');
    });
  });

  describe('getScaledNutrient', () => {
    const perServingComp: Composition = {
      servingSize: '50g',
      totalSugarG: 10,
    };

    const per100gComp: Composition = {
      servingSize: '50g',
      additionalNutrients: { basis: 'per 100g' },
      totalSugarG: 20,
    };

    it('should scale from per-serving to per-100g', () => {
      // 10g in 50g -> 20g in 100g
      const scaled = getScaledNutrient(10, 'PER_100G', perServingComp);
      expect(scaled).toBe(20);
    });

    it('should scale from per-100g to per-serving', () => {
      // 20g per 100g in a 50g serving -> 10g
      const scaled = getScaledNutrient(20, 'PER_SERVING', per100gComp);
      expect(scaled).toBe(10);
    });

    it('should return null when input is null or undefined', () => {
      expect(getScaledNutrient(null, 'PER_100G', perServingComp)).toBeNull();
      expect(getScaledNutrient(undefined, 'PER_SERVING', perServingComp)).toBeNull();
    });
  });
});
