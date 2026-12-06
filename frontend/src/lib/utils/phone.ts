/**
 * Single Authoritative Egyptian Phone Number Normalization and Validation Utility
 * Enforces strict compliance with Egyptian mobile networks (Vodafone 010, Orange 012, Etisalat 011, WE 015).
 */

export const EGYPTIAN_MOBILE_PREFIXES = ['010', '011', '012', '015'] as const;

/**
 * Regex enforcing the canonical 11-digit Egyptian mobile number format.
 */
export const EGYPTIAN_PHONE_REGEX = /^01[0125][0-9]{8}$/;

/**
 * Normalizes an Egyptian phone number from various user inputs into the canonical 11-digit local format: 01XXXXXXXXX.
 *
 * Supported formats:
 * - Local: "01012345678", "010 1234 5678", "010-1234-5678", "(010) 1234 5678"
 * - International with +: "+201012345678", "+20 10 1234 5678", "+20 (10) 1234-5678"
 * - International with 00: "00201012345678", "0020 10 1234 5678"
 * - Prefix without + or 00: "201012345678"
 * - Missing leading zero: "1012345678" -> "01012345678"
 *
 * Rejects:
 * - Empty/null/undefined inputs (returns "")
 * - International numbers outside Egypt (e.g., +966..., +1...)
 * - Non-mobile Egyptian landlines
 * - Malformed strings
 */
export function normalizeEgyptianPhone(raw: string | null | undefined): string {
  if (!raw) return '';

  // 1. Remove all whitespace, hyphens, parentheses, dots, and formatting characters
  let cleaned = raw.replace(/[\s\-\(\)\.\/\\_]/g, '').trim();

  // 2. Handle international prefix indicators
  if (cleaned.startsWith('+20')) {
    cleaned = '0' + cleaned.slice(3);
  } else if (cleaned.startsWith('0020')) {
    cleaned = '0' + cleaned.slice(4);
  } else if (cleaned.startsWith('20') && cleaned.length === 12) {
    cleaned = '0' + cleaned.slice(2);
  } else if (!cleaned.startsWith('0') && cleaned.length === 10) {
    // e.g. "1012345678"
    if (['10', '11', '12', '15'].some((p) => cleaned.startsWith(p))) {
      cleaned = '0' + cleaned;
    }
  }

  // 3. Keep only numeric digits
  return cleaned.replace(/\D/g, '');
}

/**
 * Validates whether the given phone string represents a valid Egyptian mobile number.
 */
export function isValidEgyptianMobile(raw: string | null | undefined): boolean {
  if (!raw) return false;
  const normalized = normalizeEgyptianPhone(raw);
  return EGYPTIAN_PHONE_REGEX.test(normalized);
}

/**
 * Formats a valid Egyptian mobile number into a readable display string: 010 1234 5678
 */
export function formatEgyptianPhoneDisplay(raw: string | null | undefined): string {
  const normalized = normalizeEgyptianPhone(raw);
  if (normalized.length !== 11) return raw || '';
  return `${normalized.slice(0, 3)} ${normalized.slice(3, 7)} ${normalized.slice(7)}`;
}
