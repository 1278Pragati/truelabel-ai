import { components } from '../../api/generated/schema';

export type ProductResponse = components['schemas']['ProductResponse'] & {
  id: number;
  productName: string;
  inputType: 'IMAGE' | 'BARCODE' | 'URL';
  ingredients: Ingredient[];
  claims: Claim[];
  composition: Composition;
  dataCompleteness?: DataCompleteness | null;
  mayContain?: string[] | null;
  declaredAllergens?: string[] | null;
  dataSource?: string | null;
  attribution?: string | null;
};

export type Ingredient = components['schemas']['Ingredient'] & {
  name: string;
};

export type Claim = components['schemas']['Claim'] & {
  text: string;
  category: string;
};

export type Composition = components['schemas']['Composition'];

export type DataCompleteness = components['schemas']['DataCompleteness'] & {
  status: 'COMPLETE' | 'PARTIAL';
  missingFields: string[];
  allergenInfoVerified?: boolean;
};

export type ProductUpdateRequest = Partial<components['schemas']['ProductUpdateRequest']>;
export type ProductUrlRequest = components['schemas']['ProductUrlRequest'];

export type TagResult = components['schemas']['TagResult'] & {
  value: boolean | null;
};

export type AdditiveInsight = components['schemas']['AdditiveInsight'] & {
  source?: string;
};

export type ProductInsights = components['schemas']['ProductInsights'] & {
  allergens: string[];
  mayContainAllergens: string[];
  hiddenSugars: string[];
  addedSugarTerms?: string[];
  additives: AdditiveInsight[];
  dietTags: Record<string, TagResult>;
};

export type PersonalizedReasonType =
  | 'ALLERGEN'
  | 'MAY_CONTAIN'
  | 'DIET'
  | 'CONDITION'
  | 'CUSTOM_THRESHOLD'
  | 'DATA_GAP'
  | string;

export type PersonalizedReason = components['schemas']['PersonalizedReason'] & {
  type: PersonalizedReasonType;
  severity: string;
  message: string;
};

export type ConfidenceLevel = 'HIGH' | 'MEDIUM' | 'LOW';

export type PersonalizedInsightsResponse = components['schemas']['PersonalizedInsightsResponse'] & {
  verdict: 'SAFE' | 'CAUTION' | 'AVOID' | 'UNKNOWN' | 'DATA_GAP';
  reasons: PersonalizedReason[];
  disclaimer: string;
  confidence?: ConfidenceLevel;
  dataGaps?: string[];
};

export type SafetyVerdict = PersonalizedInsightsResponse['verdict'];

export type ClaimVerdict = components['schemas']['ClaimVerdict'] & {
  claimText: string;
  verdict: string;
  reasoning: string;
  whatItImplies?: string | null;
  evidenceRequired?: string | null;
  labelSupportStatus?: 'SUPPORTED' | 'CONTRADICTED' | 'INSUFFICIENT_DATA' | string | null;
};

export interface KeyTakeaway {
  title: string;
  detail: string;
  tone: 'GOOD' | 'WATCH' | 'INFO' | string;
}

export interface ProductOverviewGuide {
  productName: string;
  category?: string | null;
  headline: string;
  introduction: string;
  whatLabelReveals: string;
  keyTakeaways: KeyTakeaway[];
  dataLimitations: string[];
}

export interface IngredientExplanation {
  position: number;
  name: string;
  declaredPercentage?: number | null;
  category: string;
  plainEnglishExplanation: string;
  typicalFunction: string;
  nutritionalSignificance: string;
  allergenFlag?: string | null;
  hiddenSugar: boolean;
  limitations?: string | null;
}

export interface IngredientEducationGuide {
  orderingRuleExplanation: string;
  firstThreeSpotlight: string;
  groupedCategoriesNote: string;
  items: IngredientExplanation[];
}

export interface GroupedIngredientItem {
  name: string;
  role: string;
  nutritionalImpact: string;
  addedSugar: boolean;
  note?: string | null;
}

export interface IngredientCategoryGroup {
  category: string;
  label: string;
  whyItMatters: string;
  items: GroupedIngredientItem[];
}

export interface HiddenIngredientsGuide {
  summary: string;
  groups: IngredientCategoryGroup[];
}

export interface AdditiveExplanation {
  code: string;
  insLabel: string;
  name: string;
  functionalCategory: string;
  concernLevel: 'LOW' | 'MEDIUM' | 'HIGH' | string;
  source?: string | null;
  catalogNote?: string | null;
  plainEnglishPurpose: string;
  roleInThisProduct: string;
  regulatoryAndSafetyContext: string;
}

export interface AdditiveEducationGuide {
  overview: string;
  items: AdditiveExplanation[];
}

export interface NutrientExplanation {
  key: string;
  label: string;
  unit: string;
  valuePer100g?: number | null;
  valuePerServing?: number | null;
  band: 'LOW' | 'MODERATE' | 'HIGH' | 'INFO' | 'MISSING' | string;
  benchmarkValue?: number | null;
  benchmarkLabel?: string | null;
  benchmarkSource?: string | null;
  percentOfBenchmarkPer100g?: number | null;
  percentOfBenchmarkPerServing?: number | null;
  whatItMeans: string;
  whyItMatters: string;
  productInterpretation: string;
}

export interface NutritionEducationGuide {
  servingSizeDeclared?: string | null;
  servingSizeGrams?: number | null;
  basisUsed: string;
  isLiquid: boolean;
  sugarTeaspoonsPer100g?: number | null;
  sugarTeaspoonsPerServing?: number | null;
  teaspoonAssumptionNote?: string | null;
  servingLimitationNote?: string | null;
  overview: string;
  nutrients: NutrientExplanation[];
}

export interface NovaGroupDefinition {
  groupNumber: number;
  title: string;
  shortDescription: string;
  examples: string;
  currentProduct: boolean;
}

export interface NovaEducationGuide {
  assignedClass: number;
  headlineReasoning: string;
  supportingIngredients: string[];
  whyItMatters: string;
  whatNovaDoesAndDoesNotTellYou: string;
  groups: NovaGroupDefinition[];
}

export interface ScoreFactorItem {
  label: string;
  pointsDelta?: number | null;
  impact: 'BASELINE' | 'PENALTY' | 'BONUS' | 'WARNING' | 'CLAMP' | 'INFO' | string;
  detail: string;
}

export interface ScoreExplanationGuide {
  score?: number | null;
  confidence?: string | null;
  isLiquid: boolean;
  baselinePoints?: number | null;
  factors: ScoreFactorItem[];
  missingNutrients: string[];
  narrative: string;
  methodologyNote: string;
}

export interface ShopperTakeawaysGuide {
  mostImportantFindings: string[];
  whatToWatchOutFor: string[];
  claimsToVerifyFurther: string[];
  whatToCompareWhenShopping: string[];
  whatYouLearned: string[];
  finalAssessment: string;
}

export interface EducationalReport {
  overview?: ProductOverviewGuide | null;
  ingredientGuide?: IngredientEducationGuide | null;
  hiddenIngredients?: HiddenIngredientsGuide | null;
  additiveGuide?: AdditiveEducationGuide | null;
  nutritionGuide?: NutritionEducationGuide | null;
  claimInvestigationNote?: string | null;
  novaGuide?: NovaEducationGuide | null;
  scoreGuide?: ScoreExplanationGuide | null;
  takeaways?: ShopperTakeawaysGuide | null;
}

export type AiReportResponse = components['schemas']['AiReportResponse'] & {
  id: number;
  productId: number;
  claimVerdicts: ClaimVerdict[];
  redFlags: string[];
  disclaimer?: string;
  regenerationThrottled?: boolean;
  deterministicNutritionScore?: NutritionScore | null;
  nutritionScore?: NutritionScore | null;
  citations?: SourceCitation[];
  guardrailStatus?: string;
  guardrailFlags?: string[];
  reportVersion?: number | null;
  educationalGuide?: EducationalReport | null;
};

export type NutritionScore = components['schemas']['NutritionScore'] & {
  confidence?: 'HIGH' | 'MEDIUM' | 'LOW' | null;
  missingNutrients?: string[] | null;
  isLiquid?: boolean | null;
};

export type NormalizedNutrition = components['schemas']['NormalizedNutrition'];

export type ProductAlternativeItem = components['schemas']['ProductAlternativeItem'] & {
  id: number;
  productName: string;
  nutritionScore: number;
  scoreDifference: number;
  reasons: string[];
};

export type ProductAlternativesResponse = components['schemas']['ProductAlternativesResponse'] & {
  originalProductId: number;
  alternatives: ProductAlternativeItem[];
  filteredOutCount?: number;
};

export interface SourceCitation {
  id: string;
  title: string;
  category?: string;
  source: string;
  snippet?: string;
  matchType?: string;
}

export interface ProductChatTurn {
  role: 'user' | 'assistant';
  content: string;
  citations?: SourceCitation[];
}

export interface ProductChatRequest {
  message: string;
  history?: ProductChatTurn[];
}

export interface ProductChatResponse {
  reply: string;
  suggestedQuestions?: string[];
  disclaimer?: string;
  citations?: SourceCitation[];
  guardrailStatus?: string;
  guardrailFlags?: string[];
}

export * from './compare.model';
