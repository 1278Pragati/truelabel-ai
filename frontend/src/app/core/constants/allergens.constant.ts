export const ALLERGEN_OPTIONS = [
  'Gluten',
  'Crustaceans',
  'Eggs',
  'Fish',
  'Peanuts',
  'Soybeans',
  'Milk',
  'Tree Nuts',
  'Celery',
  'Mustard',
  'Sesame',
  'Sulphites',
  'Lupin',
  'Molluscs',
] as const;

export type AllergenOption = (typeof ALLERGEN_OPTIONS)[number];

export const DIET_PREFERENCES = [
  { value: 'NONE', label: 'No Restriction' },
  { value: 'VEGETARIAN', label: 'Vegetarian' },
  { value: 'VEGAN', label: 'Vegan' },
  { value: 'GLUTEN_FREE', label: 'Gluten-Free' },
  { value: 'DAIRY_FREE', label: 'Dairy-Free' },
  { value: 'EGGETARIAN', label: 'Eggetarian' },
] as const;

export type DietPreference =
  | 'NONE'
  | 'VEGETARIAN'
  | 'VEGAN'
  | 'GLUTEN_FREE'
  | 'DAIRY_FREE'
  | 'EGGETARIAN';

export const HEALTH_CONDITIONS = [
  { value: 'DIABETES', label: 'Diabetes (monitor sugars)' },
  { value: 'HYPERTENSION', label: 'Hypertension (monitor sodium)' },
  { value: 'HIGH_CHOLESTEROL', label: 'High Cholesterol (monitor sat. fat)' },
] as const;

export type HealthCondition = 'DIABETES' | 'HYPERTENSION' | 'HIGH_CHOLESTEROL';
