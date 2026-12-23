import { describe, expect, it } from 'vitest';
import {
  getAdditiveRiskColors,
  getClaimVerdictVisuals,
  getConfidenceVisuals,
  getDietTagVisuals,
  getNovaVisuals,
  getReasonTypeVisuals,
  getVerdictVisuals,
} from './insight-ui.util';

describe('InsightUiUtil', () => {
  describe('getAdditiveRiskColors', () => {
    it('should map HIGH concern to red styles', () => {
      const styles = getAdditiveRiskColors('HIGH');
      expect(styles.bg).toContain('red');
      expect(styles.border).toContain('red');
      expect(styles.badge).toContain('bg-red-600');
    });

    it('should map MEDIUM concern to amber styles', () => {
      const styles = getAdditiveRiskColors('MEDIUM');
      expect(styles.bg).toContain('amber');
      expect(styles.badge).toContain('bg-amber-500');
    });

    it('should map LOW concern (or null/undefined) to green styles', () => {
      expect(getAdditiveRiskColors('LOW').bg).toContain('green');
      expect(getAdditiveRiskColors(null).bg).toContain('green');
      expect(getAdditiveRiskColors(undefined).bg).toContain('green');
    });
  });

  describe('getVerdictVisuals', () => {
    it('should return SAFE visuals with check icon and green colors', () => {
      const visuals = getVerdictVisuals('SAFE');
      expect(visuals.icon).toBe('✅');
      expect(visuals.label).toBe('Safe for your profile');
      expect(visuals.bgClasses).toContain('green');
    });

    it('should return DATA_GAP visuals with warning icon, amber colors, and not enough data label', () => {
      const visuals = getVerdictVisuals('DATA_GAP');
      expect(visuals.icon).toBe('⚠️');
      expect(visuals.label).toBe('Not enough data to confirm');
      expect(visuals.bgClasses).toContain('amber');
      expect(visuals.textClasses).toContain('amber');
    });

    it('should return CAUTION visuals with warning icon and amber colors', () => {
      const visuals = getVerdictVisuals('CAUTION');
      expect(visuals.icon).toBe('⚠️');
      expect(visuals.label).toBe('Caution advised');
      expect(visuals.bgClasses).toContain('amber');
    });

    it('should return AVOID visuals with stop icon and red colors', () => {
      const visuals = getVerdictVisuals('AVOID');
      expect(visuals.icon).toBe('⛔');
      expect(visuals.label).toBe('Avoid this product');
      expect(visuals.bgClasses).toContain('red');
    });

    it('should return UNKNOWN visuals for null, unknown, or unrecognized values', () => {
      const visuals = getVerdictVisuals('UNKNOWN');
      expect(visuals.icon).toBe('❓');
      expect(visuals.label).toBe('Safety verdict unknown');
      expect(getVerdictVisuals(null).icon).toBe('❓');
    });
  });

  describe('getConfidenceVisuals', () => {
    it('should return proper badge classes and label for HIGH, MEDIUM, LOW', () => {
      expect(getConfidenceVisuals('HIGH')?.label).toBe('High Confidence');
      expect(getConfidenceVisuals('HIGH')?.badgeClasses).toContain('green');

      expect(getConfidenceVisuals('MEDIUM')?.label).toBe('Medium Confidence');
      expect(getConfidenceVisuals('MEDIUM')?.badgeClasses).toContain('amber');

      expect(getConfidenceVisuals('LOW')?.label).toBe('Low Confidence');
      expect(getConfidenceVisuals('LOW')?.badgeClasses).toContain('red');

      expect(getConfidenceVisuals(null)).toBeNull();
      expect(getConfidenceVisuals(undefined)).toBeNull();
    });
  });

  describe('getDietTagVisuals', () => {
    it('should return suitable for true', () => {
      const visuals = getDietTagVisuals(true);
      expect(visuals.icon).toBe('✅');
      expect(visuals.label).toBe('Suitable');
    });

    it('should return not suitable for false', () => {
      const visuals = getDietTagVisuals(false);
      expect(visuals.icon).toBe('❌');
      expect(visuals.label).toBe('Not suitable');
    });

    it('should return unknown for null/undefined', () => {
      expect(getDietTagVisuals(null).icon).toBe('❓');
      expect(getDietTagVisuals(undefined).icon).toBe('❓');
    });
  });

  describe('getClaimVerdictVisuals', () => {
    it('should return proper badge and icon for each verdict type', () => {
      expect(getClaimVerdictVisuals('VERIFIED').icon).toContain('Verified');
      expect(getClaimVerdictVisuals('MISLEADING').icon).toContain('Misleading');
      expect(getClaimVerdictVisuals('FALSE').icon).toContain('Contradicted');
      expect(getClaimVerdictVisuals('UNVERIFIABLE').icon).toContain('Unverifiable');
      expect(getClaimVerdictVisuals(null).icon).toContain('Unverifiable');
    });
  });

  describe('getNovaVisuals', () => {
    it('should return NOVA 1-4 definitions', () => {
      expect(getNovaVisuals(1).title).toBe('NOVA 1');
      expect(getNovaVisuals(2).title).toBe('NOVA 2');
      expect(getNovaVisuals(3).title).toBe('NOVA 3');
      expect(getNovaVisuals(4).title).toBe('NOVA 4');
      expect(getNovaVisuals(null).title).toBe('NOVA --');
    });
  });

  describe('getReasonTypeVisuals', () => {
    it('should return amber styling and readable label for DATA_GAP', () => {
      const visuals = getReasonTypeVisuals('DATA_GAP');
      expect(visuals.label).toBe('Data Gap');
      expect(visuals.badgeClasses).toContain('bg-amber-100');
      expect(visuals.badgeClasses).toContain('text-amber-900');
      expect(visuals.badgeClasses).toContain('border-amber-300');
    });

    it('should return red styling for ALLERGEN', () => {
      const visuals = getReasonTypeVisuals('ALLERGEN');
      expect(visuals.label).toBe('Allergen Conflict');
      expect(visuals.badgeClasses).toContain('bg-red-100');
    });

    it('should return appropriate visuals for CONDITION, DIET, and CUSTOM_THRESHOLD', () => {
      expect(getReasonTypeVisuals('CONDITION').label).toBe('Health Condition');
      expect(getReasonTypeVisuals('DIET').label).toBe('Diet Preference');
      expect(getReasonTypeVisuals('CUSTOM_THRESHOLD').label).toBe('Custom Limit');
      expect(getReasonTypeVisuals('MAY_CONTAIN').label).toBe('Trace Allergen');
    });

    it('should return fallback visuals for null or unknown types', () => {
      const nullVisuals = getReasonTypeVisuals(null);
      expect(nullVisuals.label).toBe('Notice');
      expect(nullVisuals.badgeClasses).toContain('bg-gray-100');

      const customVisuals = getReasonTypeVisuals('SOMETHING_ELSE');
      expect(customVisuals.label).toBe('SOMETHING_ELSE');
    });
  });
});
