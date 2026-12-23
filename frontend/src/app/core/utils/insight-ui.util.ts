export type ConcernLevel = 'LOW' | 'MEDIUM' | 'HIGH';

export interface ChipColorStyles {
  bg: string;
  text: string;
  border: string;
  badge: string;
}

export function getAdditiveRiskColors(concern: string | null | undefined): ChipColorStyles {
  const normalized = concern?.toUpperCase();
  switch (normalized) {
    case 'HIGH':
      return {
        bg: 'bg-red-50 dark:bg-red-950/40',
        text: 'text-red-900 dark:text-red-200',
        border: 'border-red-300 dark:border-red-800/60',
        badge: 'bg-red-600 text-white',
      };
    case 'MEDIUM':
      return {
        bg: 'bg-amber-50 dark:bg-amber-950/40',
        text: 'text-amber-900 dark:text-amber-200',
        border: 'border-amber-300 dark:border-amber-800/60',
        badge: 'bg-amber-500 text-white',
      };
    case 'LOW':
    default:
      return {
        bg: 'bg-green-50 dark:bg-emerald-950/40',
        text: 'text-green-900 dark:text-emerald-200',
        border: 'border-green-300 dark:border-emerald-800/60',
        badge: 'bg-green-600 text-white',
      };
  }
}

export interface VerdictVisuals {
  icon: string;
  label: string;
  bgClasses: string;
  textClasses: string;
  borderClasses: string;
}

export function getVerdictVisuals(verdict: string | null | undefined): VerdictVisuals {
  switch (verdict?.toUpperCase()) {
    case 'SAFE':
      return {
        icon: '✅',
        label: 'Safe for your profile',
        bgClasses: 'bg-green-50 dark:bg-emerald-950/35',
        textClasses: 'text-green-900 dark:text-emerald-200',
        borderClasses: 'border-green-300 ring-green-200 dark:border-emerald-800/60 dark:ring-emerald-900/40',
      };
    case 'DATA_GAP':
      return {
        icon: '⚠️',
        label: 'Not enough data to confirm',
        bgClasses: 'bg-amber-50 dark:bg-amber-950/35',
        textClasses: 'text-amber-900 dark:text-amber-200',
        borderClasses: 'border-amber-300 ring-amber-200 dark:border-amber-800/60 dark:ring-amber-900/40',
      };
    case 'CAUTION':
      return {
        icon: '⚠️',
        label: 'Caution advised',
        bgClasses: 'bg-amber-50 dark:bg-amber-950/35',
        textClasses: 'text-amber-900 dark:text-amber-200',
        borderClasses: 'border-amber-300 ring-amber-200 dark:border-amber-800/60 dark:ring-amber-900/40',
      };
    case 'AVOID':
      return {
        icon: '⛔',
        label: 'Avoid this product',
        bgClasses: 'bg-red-50 dark:bg-red-950/35',
        textClasses: 'text-red-900 dark:text-red-200',
        borderClasses: 'border-red-300 ring-red-200 dark:border-red-800/60 dark:ring-red-900/40',
      };
    case 'UNKNOWN':
    default:
      return {
        icon: '❓',
        label: 'Safety verdict unknown',
        bgClasses: 'bg-gray-50 dark:bg-slate-900/80',
        textClasses: 'text-gray-900 dark:text-slate-100',
        borderClasses: 'border-gray-300 ring-gray-200 dark:border-slate-700 dark:ring-slate-800',
      };
  }
}

export interface ConfidenceVisuals {
  label: string;
  badgeClasses: string;
}

export function getConfidenceVisuals(confidence: string | null | undefined): ConfidenceVisuals | null {
  if (!confidence) return null;
  switch (confidence.toUpperCase()) {
    case 'HIGH':
      return {
        label: 'High Confidence',
        badgeClasses: 'bg-green-100 text-green-800 border-green-300 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-700/60',
      };
    case 'MEDIUM':
      return {
        label: 'Medium Confidence',
        badgeClasses: 'bg-amber-100 text-amber-800 border-amber-300 dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-700/60',
      };
    case 'LOW':
      return {
        label: 'Low Confidence',
        badgeClasses: 'bg-red-100 text-red-800 border-red-300 dark:bg-rose-950/60 dark:text-rose-300 dark:border-rose-700/60',
      };
    default:
      return {
        label: confidence,
        badgeClasses: 'bg-gray-100 text-gray-800 border-gray-300 dark:bg-slate-800 dark:text-slate-300 dark:border-slate-600',
      };
  }
}

export interface DietTagVisuals {
  icon: string;
  label: string;
  badgeClasses: string;
}

export function getDietTagVisuals(value: boolean | null | undefined): DietTagVisuals {
  if (value === true) {
    return {
      icon: '✅',
      label: 'Suitable',
      badgeClasses: 'bg-green-100 text-green-800 border-green-200 dark:bg-emerald-950/35 dark:text-emerald-200 dark:border-emerald-800/60',
    };
  }
  if (value === false) {
    return {
      icon: '❌',
      label: 'Not suitable',
      badgeClasses: 'bg-red-100 text-red-800 border-red-200 dark:bg-rose-950/35 dark:text-rose-200 dark:border-rose-800/60',
    };
  }
  return {
    icon: '❓',
    label: 'Unknown',
    badgeClasses: 'bg-gray-100 text-gray-800 border-gray-200 dark:bg-slate-800/70 dark:text-slate-300 dark:border-slate-700',
  };
}

export interface ClaimVerdictVisuals {
  icon: string;
  badgeClasses: string;
}

export function getClaimVerdictVisuals(verdict: string | null | undefined): ClaimVerdictVisuals {
  switch (verdict?.toUpperCase()) {
    case 'VERIFIED':
      return {
        icon: '✓ Verified',
        badgeClasses: 'bg-green-100 text-green-800 border-green-300 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-700/60',
      };
    case 'MISLEADING':
      return {
        icon: '⚠️ Misleading',
        badgeClasses: 'bg-amber-100 text-amber-800 border-amber-300 dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-700/60',
      };
    case 'FALSE':
      return {
        icon: '✕ Contradicted',
        badgeClasses: 'bg-red-100 text-red-800 border-red-300 dark:bg-rose-950/60 dark:text-rose-300 dark:border-rose-700/60',
      };
    case 'UNVERIFIABLE':
    default:
      return {
        icon: '? Unverifiable',
        badgeClasses: 'bg-gray-100 text-gray-800 border-gray-300 dark:bg-slate-700/70 dark:text-slate-300 dark:border-slate-600',
      };
  }
}

export interface NovaBadgeVisuals {
  title: string;
  plainLabel: string;
  description: string;
  colorClass: string;
}

export function getNovaVisuals(novaClass: number | null | undefined): NovaBadgeVisuals {
  switch (novaClass) {
    case 1:
      return {
        title: 'NOVA 1',
        plainLabel: 'Whole / Minimally Processed',
        description: 'Made mostly from whole or lightly cleaned foods',
        colorClass: 'bg-green-600 text-white',
      };
    case 2:
      return {
        title: 'NOVA 2',
        plainLabel: 'Culinary Ingredient',
        description: 'Pressed, milled, or refined kitchen staples (oils, sugar, flour)',
        colorClass: 'bg-yellow-500 text-white',
      };
    case 3:
      return {
        title: 'NOVA 3',
        plainLabel: 'Moderately Processed',
        description: 'Whole ingredients combined with salt, sugar, or simple processing',
        colorClass: 'bg-amber-600 text-white',
      };
    case 4:
      return {
        title: 'NOVA 4',
        plainLabel: 'Ultra-Processed',
        description: 'Industrial formulations with refined extracts or cosmetic additives',
        colorClass: 'bg-red-600 text-white',
      };
    default:
      return {
        title: 'NOVA --',
        plainLabel: 'Processing Level Unknown',
        description: 'Not enough ingredient detail to judge processing level',
        colorClass: 'bg-gray-500 text-white',
      };
  }
}

export interface ReasonTypeVisuals {
  label: string;
  badgeClasses: string;
  icon?: string;
}

export function getReasonTypeVisuals(type: string | null | undefined): ReasonTypeVisuals {
  switch (type?.toUpperCase()) {
    case 'ALLERGEN':
      return {
        label: 'Allergen Conflict',
        badgeClasses: 'bg-red-100 text-red-800 border-red-300',
        icon: '⛔',
      };
    case 'MAY_CONTAIN':
      return {
        label: 'Trace Allergen',
        badgeClasses: 'bg-amber-100 text-amber-800 border-amber-300',
        icon: '⚠️',
      };
    case 'DIET':
      return {
        label: 'Diet Preference',
        badgeClasses: 'bg-orange-100 text-orange-800 border-orange-300',
        icon: '🥗',
      };
    case 'CONDITION':
      return {
        label: 'Health Condition',
        badgeClasses: 'bg-blue-100 text-blue-800 border-blue-300',
        icon: '🩺',
      };
    case 'CUSTOM_THRESHOLD':
      return {
        label: 'Custom Limit',
        badgeClasses: 'bg-purple-100 text-purple-800 border-purple-300',
        icon: '📊',
      };
    case 'DATA_GAP':
      return {
        label: 'Data Gap',
        badgeClasses: 'bg-amber-100 text-amber-900 border-amber-300',
        icon: '⚠️',
      };
    default:
      return {
        label: type || 'Notice',
        badgeClasses: 'bg-gray-100 text-gray-800 border-gray-300',
        icon: 'ℹ️',
      };
  }
}
