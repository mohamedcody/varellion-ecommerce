import React from 'react';
import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import CheckoutPage from '@/app/checkout/page';
import { ordersService } from '@/services/orders';
import { customerService } from '@/services/customer';
import {
  ApiError,
  getAccessToken,
  requestApi,
  setAccessToken,
  setAccessTokenGetter,
  setOnAuthExpired,
  setTokenRefreshHandler,
} from '@/services/api';
import { CartItem, Order, Product } from '@/types';

const mockPush = vi.fn();
const mockClearCart = vi.fn();

let mockAuthState = {
  user: { email: 'user@varellion.com', username: 'mohamed', role: 'USER' as const },
  accessToken: 'expired-jwt' as string | null,
  isAuthenticated: true,
  isLoading: false,
  login: vi.fn(),
  register: vi.fn(),
  loginWithGoogle: vi.fn(),
  logout: vi.fn(),
};

let mockCartState = {
  items: [] as CartItem[],
  isCartOpen: false,
  totalItems: 1,
  subtotal: 2850,
  toastMessage: null as string | null,
  addItem: vi.fn(),
  removeItem: vi.fn(),
  updateQuantity: vi.fn(),
  clearCart: mockClearCart,
  openCart: vi.fn(),
  closeCart: vi.fn(),
  toggleCart: vi.fn(),
  clearToast: vi.fn(),
};

vi.mock('next/navigation', () => ({
  useRouter: () => ({ push: mockPush, replace: vi.fn() }),
  usePathname: () => '/checkout',
}));

vi.mock('next/link', () => ({
  default: ({ children, href, ...props }: React.AnchorHTMLAttributes<HTMLAnchorElement> & { href: string }) => (
    <a href={href} {...props}>
      {children}
    </a>
  ),
}));

vi.mock('next/image', () => ({
  default: ({ alt, src }: { alt: string; src: string }) => <img alt={alt} src={src} />,
}));

vi.mock('@/context/AuthContext', () => ({
  useAuth: () => mockAuthState,
}));

vi.mock('@/context/CartContext', () => ({
  useCart: () => mockCartState,
}));

const sampleProduct: Product = {
  productId: 'prod-1',
  categoryId: 'cat-1',
  slug: 'royal-watch',
  sku: 'VAR-W-01',
  nameAr: 'ساعة فاريليون كلاسيك',
  nameEn: 'Varellion Classic Watch',
  descriptionAr: 'وصف الساعة',
  descriptionEn: 'Watch description',
  price: 2850,
  stockQuantity: 10,
  reservedQuantity: 0,
  availableStock: 10,
  isActive: true,
  images: [],
};

const sampleCartItems: CartItem[] = [
  {
    cartItemId: 'cart-item-1',
    productId: 'prod-1',
    product: sampleProduct,
    quantity: 1,
    addedAt: '2026-12-01T00:00:00.000Z',
  },
];

const sampleOrderRequest = {
  customerName: 'محمد أحمد علي',
  customerPhone: '01012345678',
  shippingGovernorate: 'القاهرة',
  shippingCityArea: 'المعادي',
  shippingDetailedAddress: 'شارع 9، برج الصفا، شقة 4',
  paymentMethod: 'CASH_ON_DELIVERY' as const,
  items: [{ productId: 'prod-1', quantity: 1 }],
};

describe('Expired JWT Checkout Resilience (ORD-01)', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    mockPush.mockReset();
    mockClearCart.mockReset();
    sessionStorage.clear();

    setAccessToken(null);
    setAccessTokenGetter(() => null);
    setOnAuthExpired(() => {});
    setTokenRefreshHandler(async () => null);

    mockAuthState = {
      user: { email: 'user@varellion.com', username: 'mohamed', role: 'USER' },
      accessToken: 'expired-jwt',
      isAuthenticated: true,
      isLoading: false,
      login: vi.fn(),
      register: vi.fn(),
      loginWithGoogle: vi.fn(),
      logout: vi.fn(),
    };

    mockCartState = {
      items: sampleCartItems,
      isCartOpen: false,
      totalItems: 1,
      subtotal: 2850,
      toastMessage: null,
      addItem: vi.fn(),
      removeItem: vi.fn(),
      updateQuantity: vi.fn(),
      clearCart: mockClearCart,
      openCart: vi.fn(),
      closeCart: vi.fn(),
      toggleCart: vi.fn(),
      clearToast: vi.fn(),
    };

    vi.spyOn(customerService, 'getProfile').mockResolvedValue(null as never);
    vi.spyOn(customerService, 'saveAddress').mockResolvedValue(undefined as never);
  });

  afterEach(() => {
    cleanup();
  });

  it('transparently refreshes expired JWT and replays POST /orders once with fresh token and exact same Idempotency-Key', async () => {
    setAccessToken('expired-jwt');
    const refreshSpy = vi.fn().mockResolvedValue('fresh-jwt-token');
    setTokenRefreshHandler(refreshSpy);

    const createdOrder: Order = {
      orderId: 'ord-refreshed-1',
      orderNumber: 'VAR-20261201-7001',
      customerName: 'محمد أحمد علي',
      customerPhone: '01012345678',
      shippingGovernorate: 'القاهرة',
      shippingCityArea: 'المعادي',
      shippingDetailedAddress: 'شارع 9، برج الصفا، شقة 4',
      currency: 'EGP',
      subtotal: 2850,
      discountTotal: 0,
      shippingFee: 0,
      totalAmount: 2850,
      orderStatus: 'PENDING_CUSTOMER_CONFIRMATION',
      paymentMethod: 'CASH_ON_DELIVERY',
      items: [],
      createdAt: '2026-12-01T12:00:00.000Z',
      updatedAt: '2026-12-01T12:00:00.000Z',
    };

    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce({
        ok: false,
        status: 401,
        json: async () => ({ message: 'JWT expired' }),
      } as Response)
      .mockResolvedValueOnce({
        ok: true,
        status: 201,
        json: async () => ({ data: createdOrder }),
      } as Response);

    const result = await ordersService.createOrder({
      request: sampleOrderRequest,
      subtotal: 2850,
      shippingFee: 0,
      orderItems: [],
      isAuthenticated: true,
    });

    expect(result).toEqual(createdOrder);
    expect(refreshSpy).toHaveBeenCalledTimes(1);
    expect(getAccessToken()).toBe('fresh-jwt-token');
    expect(fetchSpy).toHaveBeenCalledTimes(2);

    const [firstUrl, firstInit] = fetchSpy.mock.calls[0];
    const [secondUrl, secondInit] = fetchSpy.mock.calls[1];

    expect(String(firstUrl)).toMatch(/\/orders$/);
    expect(String(secondUrl)).toMatch(/\/orders$/);

    const firstHeaders = firstInit?.headers as Record<string, string>;
    const secondHeaders = secondInit?.headers as Record<string, string>;

    expect(firstHeaders['Authorization']).toBe('Bearer expired-jwt');
    expect(secondHeaders['Authorization']).toBe('Bearer fresh-jwt-token');
    expect(firstHeaders['Idempotency-Key']).toBeTruthy();
    expect(secondHeaders['Idempotency-Key']).toBe(firstHeaders['Idempotency-Key']);
  });

  it('stops after 1 replay without infinite 401 loop, calls onAuthExpired, and rejects with ApiError 401 when replay also returns 401', async () => {
    setAccessToken('expired-jwt');
    const authExpiredSpy = vi.fn();
    setOnAuthExpired(authExpiredSpy);

    const refreshSpy = vi.fn().mockResolvedValue('fresh-jwt-token');
    setTokenRefreshHandler(refreshSpy);

    let callCount = 0;
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation(async () => {
      callCount += 1;
      if (callCount > 2) {
        throw new Error('Infinite 401 loop detected');
      }
      return {
        ok: false,
        status: 401,
        json: async () => ({ message: 'Authentication session expired' }),
      } as Response;
    });

    let caughtError: unknown;
    try {
      await ordersService.createOrder({
        request: sampleOrderRequest,
        subtotal: 2850,
        shippingFee: 0,
        orderItems: [],
        isAuthenticated: true,
      });
    } catch (err) {
      caughtError = err;
    }

    expect(caughtError).toBeInstanceOf(ApiError);
    expect((caughtError as ApiError).status).toBe(401);
    expect(fetchSpy).toHaveBeenCalledTimes(2);
    expect(refreshSpy).toHaveBeenCalledTimes(1);
    expect(authExpiredSpy).toHaveBeenCalledTimes(1);
  });

  it('does not loop or replay when tokenRefreshHandler resolves null, calls onAuthExpired, and rejects with ApiError 401', async () => {
    setAccessToken('expired-jwt');
    const authExpiredSpy = vi.fn();
    setOnAuthExpired(authExpiredSpy);

    const refreshSpy = vi.fn().mockResolvedValue(null);
    setTokenRefreshHandler(refreshSpy);

    let callCount = 0;
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation(async () => {
      callCount += 1;
      if (callCount > 2) {
        throw new Error('Infinite 401 loop detected');
      }
      return {
        ok: false,
        status: 401,
        json: async () => ({ message: 'Unauthorized' }),
      } as Response;
    });

    let caughtError: unknown;
    try {
      await ordersService.createOrder({
        request: sampleOrderRequest,
        subtotal: 2850,
        shippingFee: 0,
        orderItems: [],
        isAuthenticated: true,
      });
    } catch (err) {
      caughtError = err;
    }

    expect(caughtError).toBeInstanceOf(ApiError);
    expect((caughtError as ApiError).status).toBe(401);
    expect(fetchSpy).toHaveBeenCalledTimes(1);
    expect(refreshSpy).toHaveBeenCalledTimes(1);
    expect(authExpiredSpy).toHaveBeenCalledTimes(1);
  });

  it('preserves cart and shows Arabic session-expiry banner when CheckoutPage order submission rejects with ApiError 401', async () => {
    vi.spyOn(ordersService, 'createOrder').mockRejectedValue(
      new ApiError('Authentication session expired', 401)
    );

    render(<CheckoutPage />);

    fireEvent.change(screen.getByLabelText(/الاسم بالكامل/i), {
      target: { value: 'محمد أحمد علي' },
    });
    fireEvent.change(screen.getByLabelText(/رقم الموبايل للتوصيل/i), {
      target: { value: '01012345678' },
    });
    fireEvent.change(screen.getByLabelText(/المحافظة/i), {
      target: { value: 'القاهرة' },
    });
    fireEvent.change(screen.getByLabelText(/المنطقة \/ الحي/i), {
      target: { value: 'المعادي' },
    });
    fireEvent.change(screen.getByLabelText(/العنوان بالتفصيل/i), {
      target: { value: 'شارع 9، برج الصفا، شقة 4' },
    });

    fireEvent.click(screen.getByRole('button', { name: /تأكيد الطلب الآن/i }));

    await waitFor(() => {
      expect(screen.getByRole('alert')).toBeDefined();
      expect(screen.getByText(/انتهت صلاحية جلسة تسجيل الدخول/)).toBeDefined();
    });

    expect(mockClearCart).not.toHaveBeenCalled();
    expect(mockPush).not.toHaveBeenCalled();
  });

  it('strips internal _authRetried option from the fetch RequestInit on replayed requests', async () => {
    setAccessToken('expired-jwt');
    setTokenRefreshHandler(vi.fn().mockResolvedValue('fresh-jwt-token'));

    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce({
        ok: false,
        status: 401,
        json: async () => ({ message: 'JWT expired' }),
      } as Response)
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({ ok: true }),
      } as Response);

    const customHeaders = new Headers({ 'X-Custom-Header': 'preserve-me' });
    await requestApi('/customer/addresses', {
      method: 'POST',
      headers: customHeaders,
      body: JSON.stringify({ city: 'Cairo' }),
    });

    expect(fetchSpy).toHaveBeenCalledTimes(2);
    const [, firstInit] = fetchSpy.mock.calls[0];
    const [, secondInit] = fetchSpy.mock.calls[1];

    expect(firstInit).toBeDefined();
    expect(secondInit).toBeDefined();
    expect('_authRetried' in (firstInit as Record<string, unknown>)).toBe(false);
    expect('_authRetried' in (secondInit as Record<string, unknown>)).toBe(false);

    const secondHeaders = secondInit?.headers as Record<string, string>;
    expect(secondHeaders['Authorization']).toBe('Bearer fresh-jwt-token');
    expect(secondHeaders['x-custom-header']).toBe('preserve-me');
  });

  it('propagates real ApiError 409 without calling onAuthExpired when replayed request returns 409 Conflict', async () => {
    setAccessToken('expired-jwt');
    const authExpiredSpy = vi.fn();
    setOnAuthExpired(authExpiredSpy);
    const refreshSpy = vi.fn().mockResolvedValue('fresh-jwt-token');
    setTokenRefreshHandler(refreshSpy);

    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce({
        ok: false,
        status: 401,
        json: async () => ({ message: 'JWT expired' }),
      } as Response)
      .mockResolvedValueOnce({
        ok: false,
        status: 409,
        json: async () => ({ message: 'Insufficient stock for VAR-W-01' }),
      } as Response);

    let caughtError: unknown;
    try {
      await ordersService.createOrder({
        request: sampleOrderRequest,
        subtotal: 2850,
        shippingFee: 0,
        orderItems: [],
        isAuthenticated: true,
      });
    } catch (err) {
      caughtError = err;
    }

    expect(caughtError).toBeInstanceOf(ApiError);
    expect((caughtError as ApiError).status).toBe(409);
    expect((caughtError as ApiError).message).toBe('Insufficient stock for VAR-W-01');
    expect(fetchSpy).toHaveBeenCalledTimes(2);
    expect(refreshSpy).toHaveBeenCalledTimes(1);
    expect(authExpiredSpy).not.toHaveBeenCalled();
  });

  it('rejects all concurrent queued 401 requests with ApiError 401 and calls onAuthExpired once when tokenRefreshHandler resolves null', async () => {
    setAccessToken('expired-jwt');
    const authExpiredSpy = vi.fn();
    setOnAuthExpired(authExpiredSpy);

    let resolveRefresh!: (token: string | null) => void;
    const refreshSpy = vi.fn().mockImplementation(
      () =>
        new Promise<string | null>((resolve) => {
          resolveRefresh = resolve;
        })
    );
    setTokenRefreshHandler(refreshSpy);

    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation(async () => ({
      ok: false,
      status: 401,
      json: async () => ({ message: 'Session expired' }),
    }) as Response);

    const addressPromise = requestApi('/customer/addresses', {
      method: 'POST',
      body: JSON.stringify({ city: 'Cairo' }),
    }).then(
      () => {
        throw new Error('Expected address request to reject');
      },
      (err) => err
    );

    const orderPromise = ordersService
      .createOrder({
        request: sampleOrderRequest,
        subtotal: 2850,
        shippingFee: 0,
        orderItems: [],
        isAuthenticated: true,
      })
      .then(
        () => {
          throw new Error('Expected order request to reject');
        },
        (err) => err
      );

    await waitFor(() => {
      expect(fetchSpy).toHaveBeenCalledTimes(2);
      expect(refreshSpy).toHaveBeenCalledTimes(1);
    });
    await new Promise((r) => setTimeout(r, 0));

    resolveRefresh(null);

    const [addressErr, orderErr] = await Promise.all([addressPromise, orderPromise]);

    expect(addressErr).toBeInstanceOf(ApiError);
    expect((addressErr as ApiError).status).toBe(401);
    expect(orderErr).toBeInstanceOf(ApiError);
    expect((orderErr as ApiError).status).toBe(401);
    expect(authExpiredSpy).toHaveBeenCalledTimes(1);
  });
});
