import { notFound } from 'next/navigation';
import { MockPaymobClient } from './MockPaymobClient';

export const dynamic = 'force-dynamic';

/**
 * Paymob simulator route is strictly restricted to non-production environments.
 */
export default function MockPaymobPage() {
  if (process.env.NODE_ENV === 'production') {
    notFound();
  }

  return <MockPaymobClient />;
}
