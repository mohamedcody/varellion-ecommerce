import React from 'react';
import { render, screen, waitFor, cleanup } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import OrderSuccessPage from '@/app/checkout/success/page';
import { ordersService } from '@/services/orders';
import * as apiModule from '@/services/api';
import { Order } from '@/types';

let mockOrderNumberParam: string | null = null;

let mockAuthState = {
  user: null as { email: string; username: string; role: 'USER' | 'ADMIN' } | null,
  accessToken: null as string | null,
  isAuthenticated: false,
  isLoading: false,
  login: vi.fn(),
  register: vi.fn(),
  loginWithGoogle: vi.fn(),
  logout: vi.fn(),
};

vi.mock('next/navigation', () => ({
  useSearchParams: () => ({
    get: (key: string) => (key === 'orderNumber' ? mockOrderNumberParam : null),
  }),
}));

vi.mock('@/context/AuthContext', () => ({
  useAuth: () => mockAuthState,
}));

vi.mock('next/link', () => ({
  default: ({
    children,
    href,
    ...props
  }: React.AnchorHTMLAttributes<HTMLAnchorElement> & { href: string }) => (
    <a href={href} {...props}>
      {children}
    </a>
  ),
}));

const sampleGuestOrder: Order = {
  orderId: 'ord-guest-1234',
  orderNumber: 'VAR-20261201-1234',
  customerName: 'سارة محمود',
  customerPhone: '01012345678',
  shippingGovernorate: 'القاهرة',
  shippingCityArea: 'مدينة نصر',
  shippingDetailedAddress: 'شارع عباس العقاد، عمارة 15',
  currency: 'EGP',
  subtotal: 2850,
  discountTotal: 0,
  shippingFee: 0,
  totalAmount: 2850,
  orderStatus: 'PENDING_CUSTOMER_CONFIRMATION',
  paymentMethod: 'CASH_ON_DELIVERY',
  items: [
    {
      orderItemId: 'item-1',
      productId: 'prod-1',
      productNameAr: 'ساعة فاريليون كلاسيك',
      productNameEn: 'Varellion Classic Watch',
      productSku: 'VAR-W-01',
      unitPrice: 2850,
      quantity: 1,
      totalPrice: 2850,
    },
  ],
  createdAt: '2026-12-01T12:00:00.000Z',
  updatedAt: '2026-12-01T12:00:00.000Z',
};

const sampleAuthOrder: Order = {
  ...sampleGuestOrder,
  orderId: 'ord-auth-7777',
  orderNumber: 'VAR-20261201-7777',
  customerName: 'أحمد حسن',
  customerPhone: '01098765432',
};

describe('Guest Order Success & Tracking Flow', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    sessionStorage.clear();
    mockOrderNumberParam = null;
    apiModule.setAccessToken(null);
    apiModule.setAccessTokenGetter(() => null);
    mockAuthState = {
      user: null,
      accessToken: null,
      isAuthenticated: false,
      isLoading: false,
      login: vi.fn(),
      register: vi.fn(),
      loginWithGoogle: vi.fn(),
      logout: vi.fn(),
    };
  });

  afterEach(() => {
    cleanup();
  });

  it('renders guest confirmation and direct tracking link with phone from sessionStorage without calling getMyOrders', async () => {
    mockOrderNumberParam = 'VAR-20261201-1234';
    const getLastPlacedSpy = vi
      .spyOn(ordersService, 'getLastPlacedOrder')
      .mockReturnValue(sampleGuestOrder);
    const getMyOrdersSpy = vi
      .spyOn(ordersService, 'getMyOrders')
      .mockResolvedValue([]);

    render(<OrderSuccessPage />);

    await waitFor(() => {
      expect(screen.getByText('شكراً لثقتك في VARELLION!')).toBeDefined();
      expect(screen.getByText('VAR-20261201-1234')).toBeDefined();
      expect(screen.getByText('ساعة فاريليون كلاسيك')).toBeDefined();
    });

    expect(getLastPlacedSpy).toHaveBeenCalledWith('VAR-20261201-1234');
    expect(getMyOrdersSpy).not.toHaveBeenCalled();

    const trackLink = screen.getByRole('link', {
      name: /تتبع حالة شحنتك ومسار المندوب/i,
    });
    await waitFor(() => {
      const href = trackLink.getAttribute('href') ?? '';
      expect(href).toContain(
        '/track-order?orderNumber=VAR-20261201-1234&phone=01012345678'
      );
    });
  });

  it('does not call getMyOrders when unauthenticated without cached order and still shows order number and direct tracking link', async () => {
    mockOrderNumberParam = 'VAR-20261201-9999';
    apiModule.setAccessToken(null);
    expect(apiModule.getAccessToken()).toBeNull();

    const getLastPlacedSpy = vi
      .spyOn(ordersService, 'getLastPlacedOrder')
      .mockReturnValue(null);
    const getMyOrdersSpy = vi
      .spyOn(ordersService, 'getMyOrders')
      .mockResolvedValue([]);

    render(<OrderSuccessPage />);

    await waitFor(() => {
      expect(screen.getByText('VAR-20261201-9999')).toBeDefined();
    });

    expect(getLastPlacedSpy).toHaveBeenCalledWith('VAR-20261201-9999');
    expect(getMyOrdersSpy).not.toHaveBeenCalled();

    const trackLink = screen.getByRole('link', {
      name: /تتبع حالة شحنتك ومسار المندوب/i,
    });
    await waitFor(() => {
      const href = trackLink.getAttribute('href') ?? '';
      expect(href).toContain('/track-order?orderNumber=VAR-20261201-9999');
    });
  });

  it('calls getMyOrders(0, 10) when authenticated without cached order and renders matched order details and tracking link with phone', async () => {
    mockOrderNumberParam = 'VAR-20261201-7777';
    apiModule.setAccessToken('valid-token');
    mockAuthState = {
      ...mockAuthState,
      isAuthenticated: true,
      isLoading: false,
    };
    expect(apiModule.getAccessToken()).toBe('valid-token');

    const getLastPlacedSpy = vi
      .spyOn(ordersService, 'getLastPlacedOrder')
      .mockReturnValue(null);
    const getMyOrdersSpy = vi
      .spyOn(ordersService, 'getMyOrders')
      .mockResolvedValue([sampleAuthOrder]);

    render(<OrderSuccessPage />);

    await waitFor(() => {
      expect(getLastPlacedSpy).toHaveBeenCalledWith('VAR-20261201-7777');
      expect(getMyOrdersSpy).toHaveBeenCalledWith(0, 10);
      expect(screen.getByText('VAR-20261201-7777')).toBeDefined();
      expect(screen.getByText('أحمد حسن')).toBeDefined();
    });

    const trackLink = screen.getByRole('link', {
      name: /تتبع حالة شحنتك ومسار المندوب/i,
    });
    await waitFor(() => {
      const href = trackLink.getAttribute('href') ?? '';
      expect(href).toContain(
        '/track-order?orderNumber=VAR-20261201-7777&phone=01098765432'
      );
    });
  });

  it('waits for AuthProvider hydration (isLoading: true -> false) before calling getMyOrders(0, 10) on cold reload', async () => {
    mockOrderNumberParam = 'VAR-20261201-7777';
    apiModule.setAccessToken(null);
    mockAuthState = {
      ...mockAuthState,
      isAuthenticated: false,
      isLoading: true,
    };

    const getLastPlacedSpy = vi
      .spyOn(ordersService, 'getLastPlacedOrder')
      .mockReturnValue(null);
    const getMyOrdersSpy = vi
      .spyOn(ordersService, 'getMyOrders')
      .mockResolvedValue([sampleAuthOrder]);

    const { rerender } = render(<OrderSuccessPage />);

    await waitFor(() => {
      expect(getLastPlacedSpy).toHaveBeenCalledWith('VAR-20261201-7777');
    });
    expect(getMyOrdersSpy).not.toHaveBeenCalled();

    mockAuthState = {
      ...mockAuthState,
      isAuthenticated: true,
      isLoading: false,
    };
    rerender(<OrderSuccessPage />);

    await waitFor(() => {
      expect(getMyOrdersSpy).toHaveBeenCalledWith(0, 10);
      expect(screen.getByText('VAR-20261201-7777')).toBeDefined();
      expect(screen.getByText('أحمد حسن')).toBeDefined();
    });
  });

  it('trackOrder sends skipAuth (no Authorization header and no refresh on 401)', async () => {
    apiModule.setAccessToken('stale-expired-token');

    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: false,
      status: 401,
      json: async () => ({ message: 'Unauthorized' }),
    } as Response);

    const result = await ordersService.trackOrder('VAR-20261201-1234', '01012345678');

    expect(result).toBeNull();
    expect(fetchSpy).toHaveBeenCalledTimes(1);
    const [calledUrl, calledInit] = fetchSpy.mock.calls[0];
    expect(String(calledUrl)).toContain('/orders/track?');
    const sentHeaders = calledInit?.headers as Record<string, string>;
    expect(sentHeaders['Authorization']).toBeUndefined();
  });
});
