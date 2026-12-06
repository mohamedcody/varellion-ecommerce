import { describe, it, expect } from 'vitest';
import { normalizeEgyptianPhone } from '@/services/orders';
import { validateCheckoutForm, CheckoutFormValues } from '../checkout';

describe('Egyptian Phone Normalization and Validation (FIND-12)', () => {
  describe('normalizeEgyptianPhone', () => {
    it('normalizes numbers starting with 01X directly', () => {
      expect(normalizeEgyptianPhone('01012345678')).toBe('01012345678');
      expect(normalizeEgyptianPhone('01198765432')).toBe('01198765432');
      expect(normalizeEgyptianPhone('01234567890')).toBe('01234567890');
      expect(normalizeEgyptianPhone('01511223344')).toBe('01511223344');
    });

    it('normalizes +20 country code prefix', () => {
      expect(normalizeEgyptianPhone('+201012345678')).toBe('01012345678');
      expect(normalizeEgyptianPhone('+20 11 9876 5432')).toBe('01198765432');
    });

    it('normalizes 0020 international prefix', () => {
      expect(normalizeEgyptianPhone('00201012345678')).toBe('01012345678');
      expect(normalizeEgyptianPhone('0020-12-3456-7890')).toBe('01234567890');
    });

    it('normalizes numbers with internal spaces and hyphens', () => {
      expect(normalizeEgyptianPhone('010 1234 5678')).toBe('01012345678');
      expect(normalizeEgyptianPhone('011-9876-5432')).toBe('01198765432');
      expect(normalizeEgyptianPhone('(012) 3456 7890')).toBe('01234567890');
    });

    it('normalizes 10-digit number missing leading zero', () => {
      expect(normalizeEgyptianPhone('1012345678')).toBe('01012345678');
      expect(normalizeEgyptianPhone('1511223344')).toBe('01511223344');
    });

    it('handles empty or non-numeric strings safely', () => {
      expect(normalizeEgyptianPhone('')).toBe('');
      expect(normalizeEgyptianPhone('abc')).toBe('');
    });
  });

  describe('validateCheckoutForm phone validation', () => {
    const validBaseForm: CheckoutFormValues = {
      customerName: 'كريم الباز',
      customerPhone: '01012345678',
      shippingGovernorate: 'القاهرة',
      shippingCityArea: 'المعادي',
      shippingDetailedAddress: 'شارع 9 عمارة 15 الدور الرابع شقة 8',
      paymentMethod: 'CASH_ON_DELIVERY',
    };

    it('accepts normalized +20 phone number in form validation', () => {
      const result = validateCheckoutForm({
        ...validBaseForm,
        customerPhone: '+20 10 1234 5678',
      });
      expect(result.isValid).toBe(true);
      expect(result.errors.customerPhone).toBeUndefined();
    });

    it('accepts normalized 0020 phone number in form validation', () => {
      const result = validateCheckoutForm({
        ...validBaseForm,
        customerPhone: '00201198765432',
      });
      expect(result.isValid).toBe(true);
      expect(result.errors.customerPhone).toBeUndefined();
    });

    it('rejects invalid Egyptian phone numbers (wrong prefix or length)', () => {
      const resultWrongPrefix = validateCheckoutForm({
        ...validBaseForm,
        customerPhone: '01912345678', // 019 does not exist in Egypt
      });
      expect(resultWrongPrefix.isValid).toBe(false);
      expect(resultWrongPrefix.errors.customerPhone).toBeDefined();

      const resultWrongLength = validateCheckoutForm({
        ...validBaseForm,
        customerPhone: '010123456', // only 9 digits
      });
      expect(resultWrongLength.isValid).toBe(false);
      expect(resultWrongLength.errors.customerPhone).toBeDefined();
    });

    it('validates alternative phone normalization correctly', () => {
      const resultSame = validateCheckoutForm({
        ...validBaseForm,
        customerPhone: '+20 10 1234 5678',
        alternativePhone: '010-1234-5678', // Same after normalization
      });
      expect(resultSame.isValid).toBe(false);
      expect(resultSame.errors.alternativePhone).toBe('الرقم البديل يجب أن يختلف عن الرقم الأساسي');

      const resultDifferent = validateCheckoutForm({
        ...validBaseForm,
        customerPhone: '+20 10 1234 5678',
        alternativePhone: '+20 11 9876 5432',
      });
      expect(resultDifferent.isValid).toBe(true);
      expect(resultDifferent.errors.alternativePhone).toBeUndefined();
    });
  });
});
