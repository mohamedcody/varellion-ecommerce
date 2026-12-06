import React from 'react';
import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import CheckoutPage from '@/app/checkout/page';
import { ordersService } from '@/services/orders';
import { paymentService } from '@/services/payment';
import * as apiModule from '@/services/api';
import { customerService } from '@/services/customer';
import { CartItem, Order, Product } from '@/types';

const mockPush = vi.fn();
const mockClearCart = vi.fn();
const mockOpenCart = vi.fn();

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

let mockCartState = {
  items: [] as CartItem[],
  isCartOpen: false,
  totalItems: 0,
  subtotal: 0,
  toastMessage: null as string | null,
  addItem: vi.fn(),
  removeItem: vi.fn(),
  updateQuantity: vi.fn(),
  clearCart: mockClearCart,
  openCart: mockOpenCart,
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

describe('Guest Checkout (CRO-01)', () => {
  const originalOnlinePaymentFlag = process.env.NEXT_PUBLIC_ENABLE_ONLINE_PAYMENT;
  const originalAllowMockPaymentFlag = process.env.NEXT_PUBLIC_ALLOW_MOCK_PAYMENT;

  beforeEach(() => {
    vi.restoreAllMocks();
    delete process.env.NEXT_PUBLIC_ENABLE_ONLINE_PAYMENT;
    delete process.env.NEXT_PUBLIC_ALLOW_MOCK_PAYMENT;
    mockPush.mockReset();
    mockClearCart.mockReset();
    mockOpenCart.mockReset();
    sessionStorage.clear();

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
      openCart: mockOpenCart,
      closeCart: vi.fn(),
      toggleCart: vi.fn(),
      clearToast: vi.fn(),
    };

    vi.spyOn(customerService, 'getProfile').mockResolvedValue(null as any);
    vi.spyOn(customerService, 'saveAddress').mockResolvedValue(undefined as any);
  });

  afterEach(() => {
    vi.unstubAllEnvs();
    if (originalOnlinePaymentFlag === undefined) {
      delete process.env.NEXT_PUBLIC_ENABLE_ONLINE_PAYMENT;
    } else {
      process.env.NEXT_PUBLIC_ENABLE_ONLINE_PAYMENT = originalOnlinePaymentFlag;
    }
    if (originalAllowMockPaymentFlag === undefined) {
      delete process.env.NEXT_PUBLIC_ALLOW_MOCK_PAYMENT;
    } else {
      process.env.NEXT_PUBLIC_ALLOW_MOCK_PAYMENT = originalAllowMockPaymentFlag;
    }
    cleanup();
  });

  describe('CheckoutPage unauthenticated access', () => {
    it('renders the checkout shipping form for unauthenticated visitor with items in cart without redirecting to /login', () => {
      render(<CheckoutPage />);

      expect(screen.getByText('إتمام الطلب الفاخر')).toBeDefined();
      expect(screen.getByLabelText(/الاسم بالكامل/i)).toBeDefined();
      expect(screen.getByLabelText(/رقم الموبايل للتوصيل/i)).toBeDefined();
      expect(mockPush).not.toHaveBeenCalledWith(expect.stringContaining('/login'));
    });

    it('renders empty cart message for unauthenticated visitor with empty cart without redirecting to /login', () => {
      mockCartState = {
        ...mockCartState,
        items: [],
        totalItems: 0,
        subtotal: 0,
      };

      render(<CheckoutPage />);

      expect(screen.getByText('سلة الشراء فارغة')).toBeDefined();
      expect(mockPush).not.toHaveBeenCalledWith(expect.stringContaining('/login'));
    });
  });

  describe('api.getAccessToken & ordersService.createOrder endpoint routing', () => {
    const sampleRequest = {
      customerName: 'محمد أحمد علي',
      customerPhone: '01012345678',
      shippingGovernorate: 'القاهرة',
      shippingCityArea: 'المعادي',
      shippingDetailedAddress: 'شارع 9، برج الصفا',
      paymentMethod: 'CASH_ON_DELIVERY' as const,
      items: [{ productId: 'prod-1', quantity: 1 }],
    };

    it('getAccessToken returns null when unauthenticated and returns token when set', () => {
      expect(apiModule.getAccessToken()).toBeNull();

      apiModule.setAccessToken('mem-token-123');
      expect(apiModule.getAccessToken()).toBe('mem-token-123');

      apiModule.setAccessToken(null);
      apiModule.setAccessTokenGetter(() => 'getter-token-456');
      expect(apiModule.getAccessToken()).toBe('getter-token-456');
    });

    it('sends POST to /orders/guest when unauthenticated (getAccessToken is null)', async () => {
      const serverOrder = {
        orderId: 'ord-guest-1',
        orderNumber: 'VAR-20261201-1111',
        orderStatus: 'PENDING_CUSTOMER_CONFIRMATION',
      };

      const requestApiSpy = vi.spyOn(apiModule, 'requestApi').mockResolvedValue({
        data: serverOrder,
      } as any);

      const result = await ordersService.createOrder({
        request: sampleRequest,
        subtotal: 2850,
        shippingFee: 0,
        orderItems: [],
      });

      expect(requestApiSpy).toHaveBeenCalledWith('/orders/guest', {
        method: 'POST',
        headers: {
          'Idempotency-Key': expect.any(String),
        },
        body: JSON.stringify(sampleRequest),
        skipAuth: true,
      });
      expect(result).toEqual(serverOrder);
    });

    it('sends POST to /orders/guest when isAuthenticated is explicitly false even if token is set', async () => {
      apiModule.setAccessToken('stale-token');

      const requestApiSpy = vi.spyOn(apiModule, 'requestApi').mockResolvedValue({
        data: { orderId: 'ord-guest-2', orderNumber: 'VAR-20261201-2222' },
      } as any);

      await ordersService.createOrder({
        request: sampleRequest,
        subtotal: 2850,
        shippingFee: 0,
        orderItems: [],
        isAuthenticated: false,
      });

      expect(requestApiSpy).toHaveBeenCalledWith(
        '/orders/guest',
        expect.objectContaining({ method: 'POST' })
      );
    });

    it('sends POST to /orders when getAccessToken returns a token', async () => {
      apiModule.setAccessToken('valid-jwt-token');

      const requestApiSpy = vi.spyOn(apiModule, 'requestApi').mockResolvedValue({
        data: { orderId: 'ord-auth-1', orderNumber: 'VAR-20261201-3333' },
      } as any);

      await ordersService.createOrder({
        request: sampleRequest,
        subtotal: 2850,
        shippingFee: 0,
        orderItems: [],
      });

      expect(requestApiSpy).toHaveBeenCalledWith(
        '/orders',
        expect.objectContaining({ method: 'POST' })
      );
    });

    it('sends POST to /orders when isAuthenticated is explicitly true', async () => {
      const requestApiSpy = vi.spyOn(apiModule, 'requestApi').mockResolvedValue({
        data: { orderId: 'ord-auth-2', orderNumber: 'VAR-20261201-4444' },
      } as any);

      await ordersService.createOrder({
        request: sampleRequest,
        subtotal: 2850,
        shippingFee: 0,
        orderItems: [],
        isAuthenticated: true,
      });

      expect(requestApiSpy).toHaveBeenCalledWith(
        '/orders',
        expect.objectContaining({ method: 'POST' })
      );
    });
  });

  describe('ordersService.createOrder real fetch Authorization header behavior', () => {
    const sampleRequest = {
      customerName: 'محمد أحمد علي',
      customerPhone: '01012345678',
      shippingGovernorate: 'القاهرة',
      shippingCityArea: 'المعادي',
      shippingDetailedAddress: 'شارع 9، برج الصفا',
      paymentMethod: 'CASH_ON_DELIVERY' as const,
      items: [{ productId: 'prod-1', quantity: 1 }],
    };

    it('calls fetch on /orders/guest WITHOUT an Authorization header when isAuthenticated is false even if stale token is in memory', async () => {
      apiModule.setAccessToken('stale-expired-token');

      const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
        ok: true,
        status: 200,
        json: async () => ({
          data: { orderId: 'ord-guest-fetch-1', orderNumber: 'VAR-20261201-7777' },
        }),
      } as Response);

      await ordersService.createOrder({
        request: sampleRequest,
        subtotal: 2850,
        shippingFee: 0,
        orderItems: [],
        isAuthenticated: false,
      });

      expect(fetchSpy).toHaveBeenCalledTimes(1);
      const [calledUrl, calledInit] = fetchSpy.mock.calls[0];
      expect(String(calledUrl)).toContain('/orders/guest');
      const sentHeaders = calledInit?.headers as Record<string, string>;
      expect(sentHeaders['Authorization']).toBeUndefined();
    });

    it('calls fetch on /orders WITH Authorization: Bearer valid-token when isAuthenticated is true', async () => {
      apiModule.setAccessToken('valid-token');

      const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
        ok: true,
        status: 200,
        json: async () => ({
          data: { orderId: 'ord-auth-fetch-1', orderNumber: 'VAR-20261201-8888' },
        }),
      } as Response);

      await ordersService.createOrder({
        request: sampleRequest,
        subtotal: 2850,
        shippingFee: 0,
        orderItems: [],
        isAuthenticated: true,
      });

      expect(fetchSpy).toHaveBeenCalledTimes(1);
      const [calledUrl, calledInit] = fetchSpy.mock.calls[0];
      expect(String(calledUrl)).toMatch(/\/orders$/);
      const sentHeaders = calledInit?.headers as Record<string, string>;
      expect(sentHeaders['Authorization']).toBe('Bearer valid-token');
    });

    it('does not trigger 401 token refresh when /orders/guest returns 401 with isAuthenticated: false', async () => {
      apiModule.setAccessToken('stale-expired-token');

      const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
        ok: false,
        status: 401,
        json: async () => ({ message: 'Unauthorized guest request' }),
      } as Response);

      await expect(
        ordersService.createOrder({
          request: sampleRequest,
          subtotal: 2850,
          shippingFee: 0,
          orderItems: [],
          isAuthenticated: false,
        })
      ).rejects.toThrow('Unauthorized guest request');

      expect(fetchSpy).toHaveBeenCalledTimes(1);
    });
  });

  describe('CheckoutPage form submission auth propagation', () => {
    function fillValidCheckoutForm() {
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
    }

    it('passes isAuthenticated: false to ordersService.createOrder and calls /orders/guest when guest submits form', async () => {
      const requestApiSpy = vi.spyOn(apiModule, 'requestApi').mockResolvedValue({
        data: { orderId: 'ord-guest-sub', orderNumber: 'VAR-20261201-5555' },
      } as any);
      const createOrderSpy = vi.spyOn(ordersService, 'createOrder');

      render(<CheckoutPage />);
      fillValidCheckoutForm();

      fireEvent.click(screen.getByRole('button', { name: /تأكيد الطلب الآن/i }));

      await waitFor(() => {
        expect(createOrderSpy).toHaveBeenCalledWith(
          expect.objectContaining({ isAuthenticated: false })
        );
      });
      expect(requestApiSpy).toHaveBeenCalledWith(
        '/orders/guest',
        expect.objectContaining({ method: 'POST' })
      );
      expect(mockClearCart).toHaveBeenCalled();
      expect(mockPush).toHaveBeenCalledWith('/checkout/success?orderNumber=VAR-20261201-5555');
    });

    it('passes isAuthenticated: true to ordersService.createOrder and calls /orders when authenticated user submits form', async () => {
      mockAuthState = {
        ...mockAuthState,
        user: { email: 'user@varellion.com', username: 'mohamed', role: 'USER' },
        accessToken: 'jwt-user-token',
        isAuthenticated: true,
        isLoading: false,
      };

      const requestApiSpy = vi.spyOn(apiModule, 'requestApi').mockResolvedValue({
        data: { orderId: 'ord-auth-sub', orderNumber: 'VAR-20261201-6666' },
      } as any);
      const createOrderSpy = vi.spyOn(ordersService, 'createOrder');

      render(<CheckoutPage />);
      fillValidCheckoutForm();

      fireEvent.click(screen.getByRole('button', { name: /تأكيد الطلب الآن/i }));

      await waitFor(() => {
        expect(createOrderSpy).toHaveBeenCalledWith(
          expect.objectContaining({ isAuthenticated: true })
        );
      });
      expect(requestApiSpy).toHaveBeenCalledWith(
        '/orders',
        expect.objectContaining({ method: 'POST' })
      );
      expect(mockClearCart).toHaveBeenCalled();
      expect(mockPush).toHaveBeenCalledWith('/checkout/success?orderNumber=VAR-20261201-6666');
    });

    it('hides CARD payment option by default when NEXT_PUBLIC_ENABLE_ONLINE_PAYMENT is not enabled (COD-only mode)', () => {
      const { container } = render(<CheckoutPage />);

      expect(container.querySelector('#payment-opt-cod')).toBeTruthy();
      expect(container.querySelector('#payment-opt-card')).toBeNull();
    });

    it('passes isAuthenticated: false and paymentMethod: CARD to ordersService.createOrder and paymentService.initiatePaymobPayment without clearing cart before redirect when online payment is enabled', async () => {
      process.env.NEXT_PUBLIC_ENABLE_ONLINE_PAYMENT = 'true';
      const createdCardOrder: Order = {
        orderId: 'ord-guest-card-1',
        orderNumber: 'VAR-20261201-9001',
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
        paymentMethod: 'CARD',
        items: [],
        createdAt: '2026-12-01T12:00:00.000Z',
        updatedAt: '2026-12-01T12:00:00.000Z',
      };

      const requestApiSpy = vi.spyOn(apiModule, 'requestApi').mockResolvedValue({
        data: createdCardOrder,
      } as any);
      const createOrderSpy = vi.spyOn(ordersService, 'createOrder');
      const initiatePaymobSpy = vi
        .spyOn(paymentService, 'initiatePaymobPayment')
        .mockResolvedValue({
          paymentUrl: '/checkout/mock-paymob?orderNumber=VAR-20261201-9001',
          transactionId: 'txn_test_1',
          orderId: createdCardOrder.orderId,
          orderNumber: createdCardOrder.orderNumber,
        });

      const { container } = render(<CheckoutPage />);
      fillValidCheckoutForm();

      const cardOption = container.querySelector('#payment-opt-card') as HTMLElement;
      expect(cardOption).toBeTruthy();
      fireEvent.click(cardOption);

      fireEvent.click(screen.getByRole('button', { name: /المتابعة للدفع الآمن عبر Paymob/i }));

      await waitFor(() => {
        expect(createOrderSpy).toHaveBeenCalledWith(
          expect.objectContaining({
            isAuthenticated: false,
            request: expect.objectContaining({ paymentMethod: 'CARD' }),
          })
        );
        expect(initiatePaymobSpy).toHaveBeenCalledWith(
          expect.objectContaining({
            order: createdCardOrder,
            isAuthenticated: false,
          })
        );
      });

      expect(requestApiSpy).toHaveBeenCalledWith(
        '/orders/guest',
        expect.objectContaining({ method: 'POST' })
      );
      expect(mockClearCart).not.toHaveBeenCalled();
    });
  });

  describe('paymentService.initiatePaymobPayment guest skipAuth behavior', () => {
    it('does not send Authorization header and does not trigger /auth/refresh on 401 when isAuthenticated is false before falling back to /checkout/mock-paymob', async () => {
      apiModule.setAccessToken('stale-expired-token');

      const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
        ok: false,
        status: 401,
        json: async () => ({ message: 'Unauthorized guest payment initiation' }),
      } as Response);

      const guestOrder: Order = {
        orderId: 'ord-guest-pay-1',
        orderNumber: 'VAR-20261201-9002',
        customerName: 'محمد أحمد علي',
        customerPhone: '01012345678',
        shippingGovernorate: 'القاهرة',
        shippingCityArea: 'المعادي',
        shippingDetailedAddress: 'شارع 9، برج الصفا',
        currency: 'EGP',
        subtotal: 2850,
        discountTotal: 0,
        shippingFee: 0,
        totalAmount: 2850,
        orderStatus: 'PENDING_CUSTOMER_CONFIRMATION',
        paymentMethod: 'CARD',
        items: [],
        createdAt: '2026-12-01T12:00:00.000Z',
        updatedAt: '2026-12-01T12:00:00.000Z',
      };

      const result = await paymentService.initiatePaymobPayment({
        order: guestOrder,
        isAuthenticated: false,
      });

      expect(fetchSpy).toHaveBeenCalledTimes(1);
      const [calledUrl, calledInit] = fetchSpy.mock.calls[0];
      expect(String(calledUrl)).toContain('/payments/paymob/initiate');
      const sentHeaders = calledInit?.headers as Record<string, string>;
      expect(sentHeaders['Authorization']).toBeUndefined();
      expect(result.paymentUrl).toContain('/checkout/mock-paymob?orderNumber=VAR-20261201-9002');
    });

    it('never falls back to /checkout/mock-paymob in production when Paymob backend fails', async () => {
      vi.stubEnv('NODE_ENV', 'production');

      vi.spyOn(globalThis, 'fetch').mockResolvedValue({
        ok: false,
        status: 404,
        json: async () => ({ message: 'Not Found' }),
      } as Response);

      const order: Order = {
        orderId: 'ord-prod-pay-1',
        orderNumber: 'VAR-20261206-1001',
        customerName: 'محمد أحمد علي',
        customerPhone: '01012345678',
        shippingGovernorate: 'القاهرة',
        shippingCityArea: 'المعادي',
        shippingDetailedAddress: 'شارع 9، برج الصفا',
        currency: 'EGP',
        subtotal: 2850,
        discountTotal: 0,
        shippingFee: 0,
        totalAmount: 2850,
        orderStatus: 'PENDING_CUSTOMER_CONFIRMATION',
        paymentMethod: 'CARD',
        items: [],
        createdAt: '2026-12-06T12:00:00.000Z',
        updatedAt: '2026-12-06T12:00:00.000Z',
      };

      await expect(
        paymentService.initiatePaymobPayment({
          order,
          isAuthenticated: false,
        })
      ).rejects.toThrow();
    });
  });
});
