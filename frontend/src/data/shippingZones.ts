import { ShippingZone } from '@/types';

/**
 * Egyptian Shipping Zones & Rates Configuration for VARELLION.
 * Pre-mount / offline canonical fallback aligned 1:1 with backend ShippingRateCatalog (`GET /api/shipping-rates`).
 */

export interface GovernorateShippingInfo {
  governorateAr: string;
  governorateEn: string;
  zone: string;
  baseFee: number; // in EGP
  estimatedDeliveryAr: string;
  estimatedDeliveryEn: string;
}

export interface GovernorateShippingRate {
  governorateAr: string;
  governorateEn: string;
  zoneId: string;
  fee: number;
  estimatedDeliveryAr: string;
  estimatedDeliveryEn: string;
}

export interface ShippingRatesConfig {
  currency: string;
  freeShippingThreshold: number;
  defaultFallbackFee: number;
  zones: ShippingZone[];
  governorates: GovernorateShippingRate[];
}

export type LiveShippingRatesInput =
  | ShippingZone[]
  | ShippingRatesConfig
  | GovernorateShippingInfo[];

export const FREE_SHIPPING_THRESHOLD = 2500; // in EGP
export const DEFAULT_SHIPPING_FALLBACK_FEE = 60; // in EGP

const DELIVERY_EXPRESS_AR = '1 - 2 يوم عمل (شحن سريع)';
const DELIVERY_STANDARD_AR = '2 - 3 أيام عمل';
const DELIVERY_REMOTE_AR = '3 - 5 أيام عمل (محافظات الصعيد والحدود)';

const DELIVERY_EXPRESS_EN = '1 - 2 business days (Express)';
const DELIVERY_STANDARD_EN = '2 - 3 business days';
const DELIVERY_REMOTE_EN = '3 - 5 business days (Upper Egypt & Frontier)';

export const EGYPTIAN_GOVERNORATES: GovernorateShippingInfo[] = [
  // Zone 1: Greater Cairo (50 EGP)
  {
    governorateAr: 'القاهرة',
    governorateEn: 'Cairo',
    zone: 'greater_cairo',
    baseFee: 50,
    estimatedDeliveryAr: DELIVERY_EXPRESS_AR,
    estimatedDeliveryEn: DELIVERY_EXPRESS_EN,
  },
  {
    governorateAr: 'الجيزة',
    governorateEn: 'Giza',
    zone: 'greater_cairo',
    baseFee: 50,
    estimatedDeliveryAr: DELIVERY_EXPRESS_AR,
    estimatedDeliveryEn: DELIVERY_EXPRESS_EN,
  },
  {
    governorateAr: 'القليوبية',
    governorateEn: 'Qalyubia',
    zone: 'greater_cairo',
    baseFee: 50,
    estimatedDeliveryAr: DELIVERY_STANDARD_AR,
    estimatedDeliveryEn: DELIVERY_STANDARD_EN,
  },

  // Zone 2: Alexandria & Matrouh (60 EGP)
  {
    governorateAr: 'الإسكندرية',
    governorateEn: 'Alexandria',
    zone: 'alexandria',
    baseFee: 60,
    estimatedDeliveryAr: DELIVERY_STANDARD_AR,
    estimatedDeliveryEn: DELIVERY_STANDARD_EN,
  },
  {
    governorateAr: 'مطروح',
    governorateEn: 'Matrouh',
    zone: 'alexandria',
    baseFee: 60,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
    estimatedDeliveryEn: DELIVERY_REMOTE_EN,
  },

  // Zone 3: Delta & Canal Cities (65 EGP)
  {
    governorateAr: 'الدقهلية',
    governorateEn: 'Dakahlia',
    zone: 'delta_canal',
    baseFee: 65,
    estimatedDeliveryAr: DELIVERY_STANDARD_AR,
    estimatedDeliveryEn: DELIVERY_STANDARD_EN,
  },
  {
    governorateAr: 'الغربية',
    governorateEn: 'Gharbia',
    zone: 'delta_canal',
    baseFee: 65,
    estimatedDeliveryAr: DELIVERY_STANDARD_AR,
    estimatedDeliveryEn: DELIVERY_STANDARD_EN,
  },
  {
    governorateAr: 'الشرقية',
    governorateEn: 'Sharqia',
    zone: 'delta_canal',
    baseFee: 65,
    estimatedDeliveryAr: DELIVERY_STANDARD_AR,
    estimatedDeliveryEn: DELIVERY_STANDARD_EN,
  },
  {
    governorateAr: 'المنوفية',
    governorateEn: 'Monufia',
    zone: 'delta_canal',
    baseFee: 65,
    estimatedDeliveryAr: DELIVERY_STANDARD_AR,
    estimatedDeliveryEn: DELIVERY_STANDARD_EN,
  },
  {
    governorateAr: 'كفر الشيخ',
    governorateEn: 'Kafr El-Sheikh',
    zone: 'delta_canal',
    baseFee: 65,
    estimatedDeliveryAr: DELIVERY_STANDARD_AR,
    estimatedDeliveryEn: DELIVERY_STANDARD_EN,
  },
  {
    governorateAr: 'البحيرة',
    governorateEn: 'Beheira',
    zone: 'delta_canal',
    baseFee: 65,
    estimatedDeliveryAr: DELIVERY_STANDARD_AR,
    estimatedDeliveryEn: DELIVERY_STANDARD_EN,
  },
  {
    governorateAr: 'دمياط',
    governorateEn: 'Damietta',
    zone: 'delta_canal',
    baseFee: 65,
    estimatedDeliveryAr: DELIVERY_STANDARD_AR,
    estimatedDeliveryEn: DELIVERY_STANDARD_EN,
  },
  {
    governorateAr: 'بورسعيد',
    governorateEn: 'Port Said',
    zone: 'delta_canal',
    baseFee: 65,
    estimatedDeliveryAr: DELIVERY_STANDARD_AR,
    estimatedDeliveryEn: DELIVERY_STANDARD_EN,
  },
  {
    governorateAr: 'الإسماعيلية',
    governorateEn: 'Ismailia',
    zone: 'delta_canal',
    baseFee: 65,
    estimatedDeliveryAr: DELIVERY_STANDARD_AR,
    estimatedDeliveryEn: DELIVERY_STANDARD_EN,
  },
  {
    governorateAr: 'السويس',
    governorateEn: 'Suez',
    zone: 'delta_canal',
    baseFee: 65,
    estimatedDeliveryAr: DELIVERY_STANDARD_AR,
    estimatedDeliveryEn: DELIVERY_STANDARD_EN,
  },

  // Zone 4: North & Central Upper Egypt (75 EGP)
  {
    governorateAr: 'الفيوم',
    governorateEn: 'Faiyum',
    zone: 'upper_egypt_north',
    baseFee: 75,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
    estimatedDeliveryEn: DELIVERY_REMOTE_EN,
  },
  {
    governorateAr: 'بني سويف',
    governorateEn: 'Beni Suef',
    zone: 'upper_egypt_north',
    baseFee: 75,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
    estimatedDeliveryEn: DELIVERY_REMOTE_EN,
  },
  {
    governorateAr: 'المنيا',
    governorateEn: 'Minya',
    zone: 'upper_egypt_north',
    baseFee: 75,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
    estimatedDeliveryEn: DELIVERY_REMOTE_EN,
  },
  {
    governorateAr: 'أسيوط',
    governorateEn: 'Asyut',
    zone: 'upper_egypt_north',
    baseFee: 75,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
    estimatedDeliveryEn: DELIVERY_REMOTE_EN,
  },

  // Zone 5: South Upper Egypt & Frontier (85 EGP)
  {
    governorateAr: 'سوهاج',
    governorateEn: 'Sohag',
    zone: 'upper_egypt_south_frontier',
    baseFee: 85,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
    estimatedDeliveryEn: DELIVERY_REMOTE_EN,
  },
  {
    governorateAr: 'قنا',
    governorateEn: 'Qena',
    zone: 'upper_egypt_south_frontier',
    baseFee: 85,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
    estimatedDeliveryEn: DELIVERY_REMOTE_EN,
  },
  {
    governorateAr: 'الأقصر',
    governorateEn: 'Luxor',
    zone: 'upper_egypt_south_frontier',
    baseFee: 85,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
    estimatedDeliveryEn: DELIVERY_REMOTE_EN,
  },
  {
    governorateAr: 'أسوان',
    governorateEn: 'Aswan',
    zone: 'upper_egypt_south_frontier',
    baseFee: 85,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
    estimatedDeliveryEn: DELIVERY_REMOTE_EN,
  },
  {
    governorateAr: 'البحر الأحمر',
    governorateEn: 'Red Sea',
    zone: 'upper_egypt_south_frontier',
    baseFee: 85,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
    estimatedDeliveryEn: DELIVERY_REMOTE_EN,
  },
  {
    governorateAr: 'الوادي الجديد',
    governorateEn: 'New Valley',
    zone: 'upper_egypt_south_frontier',
    baseFee: 85,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
    estimatedDeliveryEn: DELIVERY_REMOTE_EN,
  },
  {
    governorateAr: 'شمال سيناء',
    governorateEn: 'North Sinai',
    zone: 'upper_egypt_south_frontier',
    baseFee: 85,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
    estimatedDeliveryEn: DELIVERY_REMOTE_EN,
  },
  {
    governorateAr: 'جنوب سيناء',
    governorateEn: 'South Sinai',
    zone: 'upper_egypt_south_frontier',
    baseFee: 85,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
    estimatedDeliveryEn: DELIVERY_REMOTE_EN,
  },
];

export const CANONICAL_SHIPPING_ZONES: ShippingZone[] = [
  {
    zoneId: 'greater_cairo',
    zoneNameAr: 'القاهرة الكبرى والجيزة والقليوبية',
    zoneNameEn: 'Greater Cairo',
    governorates: ['القاهرة', 'الجيزة', 'القليوبية'],
    fee: 50,
    estimatedDeliveryAr: DELIVERY_EXPRESS_AR,
  },
  {
    zoneId: 'alexandria',
    zoneNameAr: 'الإسكندرية ومطروح',
    zoneNameEn: 'Alexandria & Matrouh',
    governorates: ['الإسكندرية', 'مطروح'],
    fee: 60,
    estimatedDeliveryAr: DELIVERY_STANDARD_AR,
  },
  {
    zoneId: 'delta_canal',
    zoneNameAr: 'محافظات الدلتا ومدن القناة',
    zoneNameEn: 'Delta & Canal Cities',
    governorates: [
      'الدقهلية',
      'الغربية',
      'الشرقية',
      'المنوفية',
      'كفر الشيخ',
      'البحيرة',
      'دمياط',
      'بورسعيد',
      'الإسماعيلية',
      'السويس',
    ],
    fee: 65,
    estimatedDeliveryAr: DELIVERY_STANDARD_AR,
  },
  {
    zoneId: 'upper_egypt_north',
    zoneNameAr: 'شمال ووسط الصعيد',
    zoneNameEn: 'North & Central Upper Egypt',
    governorates: ['الفيوم', 'بني سويف', 'المنيا', 'أسيوط'],
    fee: 75,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
  },
  {
    zoneId: 'upper_egypt_south_frontier',
    zoneNameAr: 'جنوب الصعيد والمحافظات الحدودية',
    zoneNameEn: 'South Upper Egypt & Frontier',
    governorates: [
      'سوهاج',
      'قنا',
      'الأقصر',
      'أسوان',
      'البحر الأحمر',
      'الوادي الجديد',
      'شمال سيناء',
      'جنوب سيناء',
    ],
    fee: 85,
    estimatedDeliveryAr: DELIVERY_REMOTE_AR,
  },
];

export function getCanonicalShippingRatesConfig(): ShippingRatesConfig {
  return {
    currency: 'EGP',
    freeShippingThreshold: FREE_SHIPPING_THRESHOLD,
    defaultFallbackFee: DEFAULT_SHIPPING_FALLBACK_FEE,
    zones: CANONICAL_SHIPPING_ZONES.map((z) => ({
      ...z,
      governorates: [...z.governorates],
    })),
    governorates: EGYPTIAN_GOVERNORATES.map((g) => ({
      governorateAr: g.governorateAr,
      governorateEn: g.governorateEn,
      zoneId: g.zone,
      fee: g.baseFee,
      estimatedDeliveryAr: g.estimatedDeliveryAr,
      estimatedDeliveryEn: g.estimatedDeliveryEn,
    })),
  };
}

/**
 * Normalizes Arabic governorate spelling variants (hamza forms, ta marbuta, alif maqsura).
 */
export function normalizeArabicGovernorate(input: string): string {
  if (!input) return '';
  return input
    .trim()
    .replace(/[إأآ]/g, 'ا')
    .replace(/ة/g, 'ه')
    .replace(/ى/g, 'ي');
}

function normalizeEnglishGovernorate(input: string): string {
  if (!input) return '';
  return input.trim().replace(/-/g, ' ').replace(/\s+/g, ' ').toLowerCase();
}

function matchesGovernorateName(candidate: string, target: string): boolean {
  const candidateAr = normalizeArabicGovernorate(candidate);
  const targetAr = normalizeArabicGovernorate(target);
  const candidateEn = normalizeEnglishGovernorate(candidate);
  const targetEn = normalizeEnglishGovernorate(target);

  return (
    (targetAr.length > 0 && candidateAr.includes(targetAr)) ||
    (targetEn.length > 0 && candidateEn === targetEn)
  );
}

function findCanonicalGovernorate(governorateName: string): GovernorateShippingInfo | undefined {
  return EGYPTIAN_GOVERNORATES.find(
    (g) =>
      matchesGovernorateName(governorateName, g.governorateAr) ||
      matchesGovernorateName(governorateName, g.governorateEn)
  );
}

function isShippingRatesConfig(value: LiveShippingRatesInput): value is ShippingRatesConfig {
  return !Array.isArray(value) && typeof value === 'object' && value !== null;
}

function isShippingZoneArray(value: LiveShippingRatesInput): value is ShippingZone[] {
  return (
    Array.isArray(value) &&
    value.length > 0 &&
    typeof value[0] === 'object' &&
    value[0] !== null &&
    Array.isArray((value[0] as ShippingZone).governorates)
  );
}

/**
 * Calculates shipping fee and delivery SLA based on governorate name, subtotal,
 * and optional live rates fetched from `/api/shipping-rates`.
 */
export function calculateShippingFee(
  governorateName: string,
  subtotal: number,
  liveRates?: LiveShippingRatesInput
): {
  fee: number;
  isFree: boolean;
  estimatedDeliveryAr: string;
} {
  const threshold =
    liveRates && isShippingRatesConfig(liveRates) && typeof liveRates.freeShippingThreshold === 'number'
      ? liveRates.freeShippingThreshold
      : FREE_SHIPPING_THRESHOLD;

  if (!governorateName || !governorateName.trim()) {
    return {
      fee: 0,
      isFree: false,
      estimatedDeliveryAr: 'يُحدد بعد اختيار المحافظة',
    };
  }

  const canonical = findCanonicalGovernorate(governorateName);
  const candidateNames = [
    governorateName,
    canonical?.governorateAr,
    canonical?.governorateEn,
  ].filter((val): val is string => Boolean(val));

  const matchesCandidates = (entryName: string): boolean =>
    candidateNames.some((cand) => matchesGovernorateName(cand, entryName));

  const canonicalZoneDeliveryById: Record<string, string> = {
    greater_cairo: DELIVERY_EXPRESS_AR,
    alexandria: DELIVERY_STANDARD_AR,
    delta_canal: DELIVERY_STANDARD_AR,
    upper_egypt_north: DELIVERY_REMOTE_AR,
    upper_egypt_south_frontier: DELIVERY_REMOTE_AR,
  };

  let baseFee: number | undefined;
  let delivery: string | undefined;

  if (liveRates) {
    if (isShippingRatesConfig(liveRates)) {
      const govMatch = liveRates.governorates?.find(
        (g) => matchesCandidates(g.governorateAr) || matchesCandidates(g.governorateEn)
      );
      if (govMatch) {
        baseFee = govMatch.fee;
        delivery = govMatch.estimatedDeliveryAr || canonical?.estimatedDeliveryAr;
      } else {
        const zoneMatch = liveRates.zones?.find((z) =>
          z.governorates.some((gov) => matchesCandidates(gov))
        );
        if (zoneMatch) {
          baseFee = zoneMatch.fee;
          const isDefaultZoneSla =
            canonicalZoneDeliveryById[zoneMatch.zoneId] === zoneMatch.estimatedDeliveryAr;
          delivery =
            canonical && isDefaultZoneSla
              ? canonical.estimatedDeliveryAr
              : zoneMatch.estimatedDeliveryAr || canonical?.estimatedDeliveryAr;
        }
      }
    } else if (isShippingZoneArray(liveRates)) {
      const zoneMatch = liveRates.find((z) =>
        z.governorates.some((gov) => matchesCandidates(gov))
      );
      if (zoneMatch) {
        baseFee = zoneMatch.fee;
        const isDefaultZoneSla =
          canonicalZoneDeliveryById[zoneMatch.zoneId] === zoneMatch.estimatedDeliveryAr;
        delivery =
          canonical && isDefaultZoneSla
            ? canonical.estimatedDeliveryAr
            : zoneMatch.estimatedDeliveryAr || canonical?.estimatedDeliveryAr;
      }
    } else if (Array.isArray(liveRates)) {
      const govMatch = liveRates.find(
        (g) => matchesCandidates(g.governorateAr) || matchesCandidates(g.governorateEn)
      );
      if (govMatch) {
        baseFee = govMatch.baseFee;
        delivery = govMatch.estimatedDeliveryAr;
      }
    }
  }

  if (baseFee === undefined) {
    const fallbackFee =
      liveRates && isShippingRatesConfig(liveRates) && typeof liveRates.defaultFallbackFee === 'number'
        ? liveRates.defaultFallbackFee
        : DEFAULT_SHIPPING_FALLBACK_FEE;
    baseFee = canonical ? canonical.baseFee : fallbackFee;
  }

  if (!delivery) {
    delivery = canonical ? canonical.estimatedDeliveryAr : DELIVERY_REMOTE_AR;
  }

  if (subtotal >= threshold && subtotal > 0) {
    return {
      fee: 0,
      isFree: true,
      estimatedDeliveryAr: delivery,
    };
  }

  return {
    fee: baseFee,
    isFree: false,
    estimatedDeliveryAr: delivery,
  };
}
