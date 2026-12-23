import { describe, expect, it } from 'vitest';
import { ALLERGEN_OPTIONS, DIET_PREFERENCES } from './allergens.constant';
import allergensData from '../../../test/fixtures/allergens.json';

describe('AllergensConstant', () => {
  it('should match the backend allergens.json fixture keys exactly', () => {
    const fixtureKeys = Object.keys(allergensData);
    expect([...ALLERGEN_OPTIONS]).toEqual(fixtureKeys);
  });

  it('should include extended diet preferences GLUTEN_FREE, DAIRY_FREE, and EGGETARIAN', () => {
    const values = DIET_PREFERENCES.map((d) => d.value);
    expect(values).toContain('NONE');
    expect(values).toContain('VEGETARIAN');
    expect(values).toContain('VEGAN');
    expect(values).toContain('GLUTEN_FREE');
    expect(values).toContain('DAIRY_FREE');
    expect(values).toContain('EGGETARIAN');
  });
});
