import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import {
  CANONICAL_SHIPPING_ZONES,
  EGYPTIAN_GOVERNORATES,
  FREE_SHIPPING_THRESHOLD,
  calculateShippingFee,
  getCanonicalShippingRatesConfig,
} from '@/data/shippingZones';
import { mockShippingZones } from '@/data/mockProducts';
import { apiService, catalogService } from '@/services/api';

const EXPECTED_GOVERNORATE_FEES: Array<{ ar: string; en: string; fee: number }> = [
  { ar: 'القاهرة', en: 'Cairo', fee: 50 },
  { ar: 'الجيزة', en: 'Giza', fee: 50 },
  { ar: 'القليوبية', en: 'Qalyubia', fee: 50 },
  { ar: 'الإسكندرية', en: 'Alexandria', fee: 60 },
  { ar: 'مطروح', en: 'Matrouh', fee: 60 },
  { ar: 'الدقهلية', en: 'Dakahlia', fee: 65 },
  { ar: 'الغربية', en: 'Gharbia', fee: 65 },
  { ar: 'الشرقية', en: 'Sharqia', fee: 65 },
  { ar: 'المنوفية', en: 'Monufia', fee: 65 },
  { ar: 'كفر الشيخ', en: 'Kafr El-Sheikh', fee: 65 },
  { ar: 'البحيرة', en: 'Beheira', fee: 65 },
  { ar: 'دمياط', en: 'Damietta', fee: 65 },
  { ar: 'بورسعيد', en: 'Port Said', fee: 65 },
  { ar: 'الإسماعيلية', en: 'Ismailia', fee: 65 },
  { ar: 'السويس', en: 'Suez', fee: 65 },
  { ar: 'الفيوم', en: 'Faiyum', fee: 75 },
  { ar: 'بني سويف', en: 'Beni Suef', fee: 75 },
  { ar: 'المنيا', en: 'Minya', fee: 75 },
  { ar: 'أسيوط', en: 'Asyut', fee: 75 },
  { ar: 'سوهاج', en: 'Sohag', fee: 85 },
  { ar: 'قنا', en: 'Qena', fee: 85 },
  { ar: 'الأقصر', en: 'Luxor', fee: 85 },
  { ar: 'أسوان', en: 'Aswan', fee: 85 },
  { ar: 'البحر الأحمر', en: 'Red Sea', fee: 85 },
  { ar: 'الوادي الجديد', en: 'New Valley', fee: 85 },
  { ar: 'شمال سيناء', en: 'North Sinai', fee: 85 },
  { ar: 'جنوب سيناء', en: 'South Sinai', fee: 85 },
];

describe('SHP-01 Unified Shipping Rates', () => {
  const originalFetch = global.fetch;

  beforeEach(() => {
    vi.restoreAllMocks();
  });

  afterEach(() => {
    global.fetch = originalFetch;
  });

  it('contains zero divergent 45/80/110 fees in mockShippingZones or canonical catalog', () => {
    const forbiddenFees = new Set([45, 80, 110]);

    for (const zone of mockShippingZones) {
      expect(forbiddenFees.has(zone.fee)).toBe(false);
    }
    for (const zone of CANONICAL_SHIPPING_ZONES) {
      expect(forbiddenFees.has(zone.fee)).toBe(false);
    }
    for (const gov of EGYPTIAN_GOVERNORATES) {
      expect(forbiddenFees.has(gov.baseFee)).toBe(false);
    }
  });

  it('matches all 27 Egyptian governorates and canonical 50/60/65/75/85 tiers identically to backend', () => {
    expect(EGYPTIAN_GOVERNORATES).toHaveLength(27);

    const mockGovCount = mockShippingZones.reduce(
      (sum, zone) => sum + zone.governorates.length,
      0
    );
    const canonicalGovCount = CANONICAL_SHIPPING_ZONES.reduce(
      (sum, zone) => sum + zone.governorates.length,
      0
    );
    expect(mockGovCount).toBe(27);
    expect(canonicalGovCount).toBe(27);

    for (const expected of EXPECTED_GOVERNORATE_FEES) {
      const arCalc = calculateShippingFee(expected.ar, 1000);
      const enCalc = calculateShippingFee(expected.en, 1000);
      expect(arCalc.fee).toBe(expected.fee);
      expect(arCalc.isFree).toBe(false);
      expect(enCalc.fee).toBe(expected.fee);
      expect(apiService.calculateShippingFee(expected.ar)).toBe(expected.fee);
      expect(apiService.calculateShippingFee(expected.en)).toBe(expected.fee);
    }
  });

  it('handles Matrouh=60, Cairo=50, Arabic spelling variants, and free shipping >= 2500 EGP', () => {
    expect(FREE_SHIPPING_THRESHOLD).toBe(2500);

    expect(calculateShippingFee('Cairo', 500)).toEqual({
      fee: 50,
      isFree: false,
      estimatedDeliveryAr: '1 - 2 يوم عمل (شحن سريع)',
    });
    expect(calculateShippingFee('القاهره', 500).fee).toBe(50);
    expect(calculateShippingFee('Matrouh', 500).fee).toBe(60);
    expect(calculateShippingFee('مطروح', 500).fee).toBe(60);
    expect(calculateShippingFee('المنصورة - الدقهلية', 500).fee).toBe(65);
    expect(calculateShippingFee('بنى سويف', 500).fee).toBe(75);
    expect(calculateShippingFee('Kafr El Sheikh', 500).fee).toBe(65);

    expect(calculateShippingFee('أسوان', 2499)).toMatchObject({
      fee: 85,
      isFree: false,
    });
    expect(calculateShippingFee('أسوان', 2500)).toMatchObject({
      fee: 0,
      isFree: true,
    });
    expect(calculateShippingFee('Cairo', 3200)).toMatchObject({
      fee: 0,
      isFree: true,
    });
    expect(apiService.calculateShippingFee('أسوان', 2500)).toBe(0);
  });

  it('fetches GET /api/shipping-rates via apiService.getShippingZones() and uses live rates in calculations', async () => {
    const liveConfig = getCanonicalShippingRatesConfig();
    liveConfig.zones[0].fee = 55;
    liveConfig.governorates[0].fee = 55;

    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        timestamp: '2026-12-03T19:00:00',
        success: true,
        message: 'Operation successful',
        data: liveConfig,
      }),
    });
    global.fetch = fetchMock as unknown as typeof fetch;

    expect(apiService).toBe(catalogService);

    const zones = await apiService.getShippingZones();

    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [calledUrl] = fetchMock.mock.calls[0];
    expect(String(calledUrl)).toMatch(/\/api\/shipping-rates$/);
    expect(zones).toHaveLength(5);

    // Passing live zones overrides static fallback fees
    expect(calculateShippingFee('Cairo', 1000, zones).fee).toBe(55);
    expect(calculateShippingFee('القاهرة', 1000, zones).fee).toBe(55);
    expect(apiService.calculateShippingFee('Cairo', 1000, zones)).toBe(55);
    expect(apiService.calculateShippingFee('Cairo', zones)).toBe(55);

    // Free shipping threshold still zeroes out live fee
    expect(calculateShippingFee('Cairo', 2500, zones)).toMatchObject({
      fee: 0,
      isFree: true,
    });
  });

  it('fetches full ShippingRatesConfig via getShippingRatesConfig() and rejects cleanly on HTTP error', async () => {
    const liveConfig = getCanonicalShippingRatesConfig();
    const fetchOkMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        timestamp: '2026-12-03T19:00:00',
        success: true,
        message: 'Operation successful',
        data: liveConfig,
      }),
    });
    global.fetch = fetchOkMock as unknown as typeof fetch;

    const loadedConfig = await apiService.getShippingRatesConfig();
    expect(loadedConfig.currency).toBe('EGP');
    expect(loadedConfig.freeShippingThreshold).toBe(2500);
    expect(loadedConfig.zones).toHaveLength(5);
    expect(loadedConfig.governorates).toHaveLength(27);

    const customZones = loadedConfig.zones.map((z, idx) =>
      idx === 0 ? { ...z, fee: 58, estimatedDeliveryAr: 'توصيل فوري في نفس اليوم' } : z
    );
    expect(calculateShippingFee('Cairo', 500, customZones)).toEqual({
      fee: 58,
      isFree: false,
      estimatedDeliveryAr: 'توصيل فوري في نفس اليوم',
    });

    const fetchFailMock = vi.fn().mockRejectedValue(new Error('Network offline'));
    global.fetch = fetchFailMock as unknown as typeof fetch;
    await expect(apiService.getShippingZones()).rejects.toThrow('Network offline');
  });
});
