import React from 'react';
import { render, screen, fireEvent, waitFor, cleanup, act } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import PaymentCallbackPage from '@/app/checkout/callback/page';
import { ordersService } from '@/services/orders';
import { ApiError } from '@/services/api';
import { Order } from '@/types';

const mockPush = vi.fn();
const mockClearCart = vi.fn();

let currentSearchParams = new URLSearchParams();

interface MockAuthState {
  user: { email: string; username: string; role: 'USER' | 'ADMIN' } | null;
  accessToken: string | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  login: ReturnType<typeof vi.fn>;
  register: ReturnType<typeof vi.fn>;
  loginWithGoogle: ReturnType<typeof vi.fn>;
  logout: ReturnType<typeof vi.fn>;
}

let mockAuthState: MockAuthState = {
  user: null,
  accessToken: null,
  isAuthenticated: false,
  isLoading: false,
  login: vi.fn(),
  register: vi.fn(),
  loginWithGoogle: vi.fn(),
  logout: vi.fn(),
};

vi.mock('next/navigation', () => ({
  useRouter: () => ({ push: mockPush, replace: vi.fn() }),
  useSearchParams: () => currentSearchParams,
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

vi.mock('@/context/AuthContext', () => ({
  useAuth: () => mockAuthState,
}));

vi.mock('@/context/CartContext', () => ({
  useCart: () => ({
    items: [],
    isCartOpen: false,
    totalItems: 0,
    subtotal: 0,
    toastMessage: null,
    addItem: vi.fn(),
    removeItem: vi.fn(),
    updateQuantity: vi.fn(),
    clearCart: mockClearCart,
    openCart: vi.fn(),
    closeCart: vi.fn(),
    toggleCart: vi.fn(),
    clearToast: vi.fn(),
  }),
}));

const sampleCachedOrder: Order = {
  orderId: 'ord-callback-001',
  orderNumber: 'VAR-20261203-1001',
  customerName: 'كريم عبدالله',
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
  createdAt: '2026-12-03T12:00:00.000Z',
  updatedAt: '2026-12-03T12:00:00.000Z',
};

describe('PaymentCallbackPage - CRO-02 Guest SessionStorage Recovery', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.useRealTimers();
    sessionStorage.clear();
    mockPush.mockReset();
    mockClearCart.mockReset();
    currentSearchParams = new URLSearchParams('success=false&orderNumber=VAR-20261203-1001');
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
    vi.useRealTimers();
    cleanup();
  });

  it('prompts guest for Egyptian phone when sessionStorage is absent, validates format, and submits normalized phone to convertToCod', async () => {
    vi.spyOn(ordersService, 'getLastPlacedOrder').mockReturnValue(null);
    const convertToCodSpy = vi.spyOn(ordersService, 'convertToCod').mockResolvedValue({
      ...sampleCachedOrder,
      paymentMethod: 'CASH_ON_DELIVERY',
    });

    render(<PaymentCallbackPage />);

    // Phone prompt is shown upfront inside the conversion card
    const phoneInput = await screen.findByLabelText(/رقم الهاتف المسجل بالطلب/i);
    expect(phoneInput).toBeDefined();
    expect(phoneInput.getAttribute('dir')).toBe('ltr');
    expect(phoneInput.getAttribute('placeholder')).toBe('01XXXXXXXXX');
    expect(phoneInput.getAttribute('id')).toBe('cod-verification-phone');
    expect(phoneInput.getAttribute('aria-invalid')).toBe('false');
    expect(screen.getByText(/إعادة تعيين جلسة المتصفح/i)).toBeDefined();

    // Clicking convert without entering phone shows Arabic validation error and never calls API
    const convertBtn = screen.getByRole('button', {
      name: /تأكيد الطلب الآن كـ \(الدفع عند الاستلام\)/i,
    });
    fireEvent.click(convertBtn);

    await waitFor(() => {
      expect(
        screen.getByText('يرجى إدخال رقم هاتف مصري صحيح مكون من 11 رقماً')
      ).toBeDefined();
    });
    expect(phoneInput.getAttribute('aria-invalid')).toBe('true');
    expect(convertToCodSpy).not.toHaveBeenCalled();

    // Invalid Egyptian phone prefix/length also rejected cleanly
    fireEvent.change(phoneInput, { target: { value: '01312345678' } });
    fireEvent.click(convertBtn);

    await waitFor(() => {
      expect(
        screen.getByText('يرجى إدخال رقم هاتف مصري صحيح مكون من 11 رقماً')
      ).toBeDefined();
    });
    expect(convertToCodSpy).not.toHaveBeenCalled();

    // Valid Egyptian phone submits cleanly and navigates to success page
    fireEvent.change(phoneInput, { target: { value: '01012345678' } });
    fireEvent.click(convertBtn);

    await waitFor(() => {
      expect(convertToCodSpy).toHaveBeenCalledWith({
        orderNumber: 'VAR-20261203-1001',
        phone: '01012345678',
      });
      expect(mockClearCart).toHaveBeenCalledTimes(1);
      expect(mockPush).toHaveBeenCalledWith(
        '/checkout/success?orderNumber=VAR-20261203-1001&converted_to_cod=true'
      );
    });
  });

  it('normalizes +20 and whitespace in guest phone input before calling convertToCod', async () => {
    vi.spyOn(ordersService, 'getLastPlacedOrder').mockReturnValue(null);
    const convertToCodSpy = vi.spyOn(ordersService, 'convertToCod').mockResolvedValue({
      ...sampleCachedOrder,
      paymentMethod: 'CASH_ON_DELIVERY',
    });

    render(<PaymentCallbackPage />);

    const phoneInput = await screen.findByLabelText(/رقم الهاتف المسجل بالطلب/i);
    fireEvent.change(phoneInput, { target: { value: '+20 10 1234 5678' } });

    const convertBtn = screen.getByRole('button', {
      name: /تأكيد الطلب الآن كـ \(الدفع عند الاستلام\)/i,
    });
    fireEvent.click(convertBtn);

    await waitFor(() => {
      expect(convertToCodSpy).toHaveBeenCalledWith({
        orderNumber: 'VAR-20261203-1001',
        phone: '01012345678',
      });
      expect(mockClearCart).toHaveBeenCalledTimes(1);
    });
  });

  it('converts immediately using cached.customerPhone and clears cart when sessionStorage has order', async () => {
    vi.spyOn(ordersService, 'getLastPlacedOrder').mockReturnValue(sampleCachedOrder);
    const convertToCodSpy = vi.spyOn(ordersService, 'convertToCod').mockResolvedValue({
      ...sampleCachedOrder,
      paymentMethod: 'CASH_ON_DELIVERY',
    });

    render(<PaymentCallbackPage />);

    expect(screen.queryByLabelText(/رقم الهاتف المسجل بالطلب/i)).toBeNull();

    const convertBtn = screen.getByRole('button', {
      name: /تأكيد الطلب الآن كـ \(الدفع عند الاستلام\)/i,
    });
    fireEvent.click(convertBtn);

    await waitFor(() => {
      expect(convertToCodSpy).toHaveBeenCalledWith({
        orderNumber: 'VAR-20261203-1001',
        phone: '01012345678',
      });
      expect(mockClearCart).toHaveBeenCalledTimes(1);
      expect(mockPush).toHaveBeenCalledWith(
        '/checkout/success?orderNumber=VAR-20261203-1001&converted_to_cod=true'
      );
    });
  });

  it('converts immediately without demanding phone for authenticated user, and reveals phone fallback if backend rejects due to missing phone', async () => {
    mockAuthState = {
      ...mockAuthState,
      user: { email: 'vip@varellion.com', username: 'vipuser', role: 'USER' },
      accessToken: 'valid-jwt-token',
      isAuthenticated: true,
      isLoading: false,
    };

    vi.spyOn(ordersService, 'getLastPlacedOrder').mockReturnValue(null);
    const convertToCodSpy = vi
      .spyOn(ordersService, 'convertToCod')
      .mockRejectedValueOnce(new ApiError('رقم الهاتف المسجل مطلوب لتأكيد تحويل الطلب', 400))
      .mockResolvedValueOnce({
        ...sampleCachedOrder,
        paymentMethod: 'CASH_ON_DELIVERY',
      });

    render(<PaymentCallbackPage />);

    // No redundant phone prompt initially when authenticated
    expect(screen.queryByLabelText(/رقم الهاتف المسجل بالطلب/i)).toBeNull();

    const convertBtn = screen.getByRole('button', {
      name: /تأكيد الطلب الآن كـ \(الدفع عند الاستلام\)/i,
    });
    fireEvent.click(convertBtn);

    await waitFor(() => {
      expect(convertToCodSpy).toHaveBeenNthCalledWith(1, {
        orderNumber: 'VAR-20261203-1001',
        phone: undefined,
      });
    });

    // Backend missing-phone error cleanly reveals phone input fallback
    const fallbackPhoneInput = await screen.findByLabelText(/رقم الهاتف المسجل بالطلب/i);
    expect(fallbackPhoneInput).toBeDefined();
    expect(screen.getByRole('alert').textContent).toContain(
      'رقم الهاتف المسجل مطلوب لتأكيد تحويل الطلب'
    );

    // Entering phone and retrying succeeds cleanly
    fireEvent.change(fallbackPhoneInput, { target: { value: '01012345678' } });
    fireEvent.click(convertBtn);

    await waitFor(() => {
      expect(convertToCodSpy).toHaveBeenNthCalledWith(2, {
        orderNumber: 'VAR-20261203-1001',
        phone: '01012345678',
      });
      expect(mockClearCart).toHaveBeenCalledTimes(1);
      expect(mockPush).toHaveBeenCalledWith(
        '/checkout/success?orderNumber=VAR-20261203-1001&converted_to_cod=true'
      );
    });
  });

  it('reveals phone fallback when authenticated conversion rejects with 401 session expired', async () => {
    mockAuthState = {
      ...mockAuthState,
      user: { email: 'vip@varellion.com', username: 'vipuser', role: 'USER' },
      accessToken: 'stale-jwt-token',
      isAuthenticated: true,
      isLoading: false,
    };

    vi.spyOn(ordersService, 'getLastPlacedOrder').mockReturnValue(null);
    vi.spyOn(ordersService, 'convertToCod').mockRejectedValueOnce(
      new ApiError('Authentication session expired', 401)
    );

    render(<PaymentCallbackPage />);

    const convertBtn = screen.getByRole('button', {
      name: /تأكيد الطلب الآن كـ \(الدفع عند الاستلام\)/i,
    });
    fireEvent.click(convertBtn);

    const fallbackPhoneInput = await screen.findByLabelText(/رقم الهاتف المسجل بالطلب/i);
    expect(fallbackPhoneInput).toBeDefined();
    expect(screen.getByRole('alert').textContent).toContain('انتهت جلسة التحقق');
  });

  it('supports merchant_order_id fallback and VAR-ORD-PENDING fallback when orderNumber query param is missing', async () => {
    vi.spyOn(ordersService, 'getLastPlacedOrder').mockReturnValue(null);

    currentSearchParams = new URLSearchParams('success=false&merchant_order_id=VAR-20261203-8888');
    const { unmount } = render(<PaymentCallbackPage />);
    expect(screen.getByText('VAR-20261203-8888')).toBeDefined();
    unmount();

    currentSearchParams = new URLSearchParams('success=false');
    render(<PaymentCallbackPage />);
    expect(screen.getByText('VAR-ORD-PENDING')).toBeDefined();
  });

  it('disables submit button and displays loading spinner while conversion request is in flight', async () => {
    vi.spyOn(ordersService, 'getLastPlacedOrder').mockReturnValue(sampleCachedOrder);

    let resolveConversion: ((order: Order) => void) | undefined;
    const pendingPromise = new Promise<Order>((resolve) => {
      resolveConversion = resolve;
    });
    vi.spyOn(ordersService, 'convertToCod').mockReturnValue(pendingPromise);

    render(<PaymentCallbackPage />);

    const convertBtn = screen.getByRole('button', {
      name: /تأكيد الطلب الآن كـ \(الدفع عند الاستلام\)/i,
    }) as HTMLButtonElement;
    fireEvent.click(convertBtn);

    await waitFor(() => {
      expect(convertBtn.disabled).toBe(true);
      expect(convertBtn.getAttribute('aria-busy')).toBe('true');
      expect(screen.getByText('جاري تحويل الطلب للدفع كاش…')).toBeDefined();
    });

    await act(async () => {
      resolveConversion?.({
        ...sampleCachedOrder,
        paymentMethod: 'CASH_ON_DELIVERY',
      });
    });

    await waitFor(() => {
      expect(mockClearCart).toHaveBeenCalledTimes(1);
    });
  });

  it('marks cached order CONFIRMED, clears cart, and redirects to success on success=true', () => {
    vi.useFakeTimers();
    currentSearchParams = new URLSearchParams(
      'success=true&merchant_order_id=VAR-20261203-1001&transactionId=TXN-999'
    );
    vi.spyOn(ordersService, 'getLastPlacedOrder').mockReturnValue({ ...sampleCachedOrder });

    render(<PaymentCallbackPage />);

    expect(mockClearCart).toHaveBeenCalledTimes(1);
    const updatedRaw = sessionStorage.getItem('varellion_last_order');
    expect(updatedRaw).not.toBeNull();
    expect(JSON.parse(updatedRaw as string).orderStatus).toBe('CONFIRMED');

    act(() => {
      vi.advanceTimersByTime(1500);
    });

    expect(mockPush).toHaveBeenCalledWith('/checkout/success?orderNumber=VAR-20261203-1001');
  });
});
