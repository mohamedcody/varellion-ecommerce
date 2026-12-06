import React from 'react';
import { render, screen, cleanup } from '@testing-library/react';
import { describe, it, expect, vi, afterEach } from 'vitest';
import MockPaymobPage from '../page';

const mockNotFound = vi.fn(() => {
  throw new Error('NEXT_NOT_FOUND');
});

vi.mock('next/navigation', () => ({
  notFound: () => mockNotFound(),
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
  useSearchParams: () => new URLSearchParams('orderNumber=VAR-20261206-0001&amount=1500'),
}));

describe('MockPaymobPage environment guard', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    mockNotFound.mockClear();
    cleanup();
  });

  it('calls notFound() in production so the simulator is unreachable live', () => {
    vi.stubEnv('NODE_ENV', 'production');

    expect(() => MockPaymobPage()).toThrow('NEXT_NOT_FOUND');
    expect(mockNotFound).toHaveBeenCalledTimes(1);
  });

  it('renders the sandbox simulator in non-production environments', () => {
    vi.stubEnv('NODE_ENV', 'test');

    render(<MockPaymobPage />);
    expect(mockNotFound).not.toHaveBeenCalled();
    expect(screen.getByText(/Paymob Sandbox Simulator/i)).toBeDefined();
  });
});
