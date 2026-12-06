import { describe, it, expect } from 'vitest';
import {
  normalizeEgyptianPhone,
  isValidEgyptianMobile,
  formatEgyptianPhoneDisplay,
} from '../phone';

describe('Egyptian Phone Utility (phone.ts)', () => {
  describe('normalizeEgyptianPhone', () => {
    it('normalizes standard 11-digit local Egyptian numbers', () => {
      expect(normalizeEgyptianPhone('01012345678')).toBe('01012345678');
      expect(normalizeEgyptianPhone('01112345678')).toBe('01112345678');
      expect(normalizeEgyptianPhone('01212345678')).toBe('01212345678');
      expect(normalizeEgyptianPhone('01512345678')).toBe('01512345678');
    });

    it('strips spaces, dashes, and parentheses from local numbers', () => {
      expect(normalizeEgyptianPhone('010 1234 5678')).toBe('01012345678');
      expect(normalizeEgyptianPhone('011-1234-5678')).toBe('01112345678');
      expect(normalizeEgyptianPhone('(012) 1234 5678')).toBe('01212345678');
      expect(normalizeEgyptianPhone('015.1234.5678')).toBe('01512345678');
    });

    it('normalizes numbers with international +20 prefix', () => {
      expect(normalizeEgyptianPhone('+201012345678')).toBe('01012345678');
      expect(normalizeEgyptianPhone('+20 10 1234 5678')).toBe('01012345678');
      expect(normalizeEgyptianPhone('+20 (11) 1234-5678')).toBe('01112345678');
    });

    it('normalizes numbers with 0020 prefix', () => {
      expect(normalizeEgyptianPhone('00201012345678')).toBe('01012345678');
      expect(normalizeEgyptianPhone('0020 12 1234 5678')).toBe('01212345678');
    });

    it('normalizes numbers starting with 20 without + or 00', () => {
      expect(normalizeEgyptianPhone('201012345678')).toBe('01012345678');
      expect(normalizeEgyptianPhone('201512345678')).toBe('01512345678');
    });

    it('normalizes 10-digit numbers missing leading zero', () => {
      expect(normalizeEgyptianPhone('1012345678')).toBe('01012345678');
      expect(normalizeEgyptianPhone('1112345678')).toBe('01112345678');
      expect(normalizeEgyptianPhone('1212345678')).toBe('01212345678');
      expect(normalizeEgyptianPhone('1512345678')).toBe('01512345678');
    });

    it('returns empty string for falsy inputs', () => {
      expect(normalizeEgyptianPhone('')).toBe('');
      expect(normalizeEgyptianPhone(null)).toBe('');
      expect(normalizeEgyptianPhone(undefined)).toBe('');
    });
  });

  describe('isValidEgyptianMobile', () => {
    it('accepts valid Egyptian mobile numbers across all operators', () => {
      expect(isValidEgyptianMobile('01012345678')).toBe(true);
      expect(isValidEgyptianMobile('01112345678')).toBe(true);
      expect(isValidEgyptianMobile('01212345678')).toBe(true);
      expect(isValidEgyptianMobile('01512345678')).toBe(true);
      expect(isValidEgyptianMobile('+20 10 1234 5678')).toBe(true);
      expect(isValidEgyptianMobile('00201012345678')).toBe(true);
    });

    it('rejects invalid prefixes', () => {
      expect(isValidEgyptianMobile('01312345678')).toBe(false);
      expect(isValidEgyptianMobile('01412345678')).toBe(false);
      expect(isValidEgyptianMobile('01612345678')).toBe(false);
      expect(isValidEgyptianMobile('01712345678')).toBe(false);
      expect(isValidEgyptianMobile('01812345678')).toBe(false);
      expect(isValidEgyptianMobile('01912345678')).toBe(false);
    });

    it('rejects numbers with invalid lengths', () => {
      expect(isValidEgyptianMobile('0101234567')).toBe(false); // 10 digits
      expect(isValidEgyptianMobile('010123456789')).toBe(false); // 12 digits
      expect(isValidEgyptianMobile('12345')).toBe(false);
    });

    it('rejects foreign numbers', () => {
      expect(isValidEgyptianMobile('+966501234567')).toBe(false); // Saudi Arabia
      expect(isValidEgyptianMobile('+12025550123')).toBe(false); // USA
    });

    it('rejects empty or whitespace inputs', () => {
      expect(isValidEgyptianMobile('')).toBe(false);
      expect(isValidEgyptianMobile('   ')).toBe(false);
      expect(isValidEgyptianMobile(null)).toBe(false);
      expect(isValidEgyptianMobile(undefined)).toBe(false);
    });
  });

  describe('formatEgyptianPhoneDisplay', () => {
    it('formats 11-digit numbers into readable format', () => {
      expect(formatEgyptianPhoneDisplay('01012345678')).toBe('010 1234 5678');
      expect(formatEgyptianPhoneDisplay('+201012345678')).toBe('010 1234 5678');
    });
  });
});
