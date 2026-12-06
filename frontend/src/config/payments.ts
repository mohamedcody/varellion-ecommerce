/**
 * Feature gates for electronic payment gateways and development simulators.
 *
 * Online card checkout defaults to disabled (`false`) until Paymob backend
 * initiation and verified HMAC webhook callbacks are deployed.
 */
export function isOnlinePaymentEnabled(): boolean {
  return process.env.NEXT_PUBLIC_ENABLE_ONLINE_PAYMENT === 'true';
}

/**
 * Simulator fallback is strictly forbidden in production builds/runtime.
 */
export function isMockPaymentFallbackEnabled(): boolean {
  return (
    process.env.NODE_ENV !== 'production' &&
    (process.env.NODE_ENV === 'test' ||
      process.env.NEXT_PUBLIC_ALLOW_MOCK_PAYMENT === 'true')
  );
}
