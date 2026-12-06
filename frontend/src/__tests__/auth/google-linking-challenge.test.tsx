import React from 'react';
import { render, screen, fireEvent, waitFor, act, cleanup } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { authService } from '@/services/auth';
import { ApiError } from '@/services/api';
import { GoogleSignInButton } from '@/components/auth/GoogleSignInButton';
import RegisterPage from '@/app/register/page';

const mockPush = vi.fn();
const mockLoginWithGoogle = vi.fn();
const mockRegister = vi.fn();

vi.mock('next/navigation', () => ({
  useRouter: () => ({ push: mockPush }),
  useSearchParams: () => new URLSearchParams(),
}));

vi.mock('next/script', () => ({
  default: () => null,
}));

vi.mock('@/context/AuthContext', () => ({
  useAuth: () => ({
    user: null,
    accessToken: null,
    isAuthenticated: false,
    isLoading: false,
    login: vi.fn(),
    register: mockRegister,
    loginWithGoogle: mockLoginWithGoogle,
    logout: vi.fn(),
  }),
}));

describe('SEC-02 Google Account Linking Challenge & Auth UX', () => {
  let capturedGoogleCallback: ((response: { credential?: string }) => void) | null = null;
  const originalFetch = global.fetch;

  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
    sessionStorage.clear();
    capturedGoogleCallback = null;

    window.google = {
      accounts: {
        id: {
          initialize: vi.fn((config) => {
            capturedGoogleCallback = config.callback;
          }),
          renderButton: vi.fn(),
          prompt: vi.fn(),
        },
      },
    };
  });

  afterEach(() => {
    cleanup();
    global.fetch = originalFetch;
    delete window.google;
  });

  describe('authService.googleLogin', () => {
    it('sends { idToken } without password when password is omitted', async () => {
      const mockFetch = vi.fn().mockResolvedValue({
        ok: true,
        json: async () => ({
          success: true,
          data: {
            accessToken: 'jwt-access-token',
            email: 'user@example.com',
            username: 'user1',
            role: 'USER',
            message: 'ok',
          },
        }),
      });
      global.fetch = mockFetch;

      await authService.googleLogin('google-id-token-abc');

      expect(mockFetch).toHaveBeenCalledTimes(1);
      const [url, init] = mockFetch.mock.calls[0];
      expect(url).toContain('/auth/google');
      expect(init.method).toBe('POST');
      const parsedBody = JSON.parse(init.body as string);
      expect(parsedBody).toEqual({ idToken: 'google-id-token-abc' });
      expect('password' in parsedBody).toBe(false);
    });

    it('sends { idToken, password } when password is provided', async () => {
      const mockFetch = vi.fn().mockResolvedValue({
        ok: true,
        json: async () => ({
          success: true,
          data: {
            accessToken: 'jwt-access-token',
            email: 'user@example.com',
            username: 'user1',
            role: 'USER',
            message: 'ok',
          },
        }),
      });
      global.fetch = mockFetch;

      await authService.googleLogin('google-id-token-abc', 'MyPass123!');

      expect(mockFetch).toHaveBeenCalledTimes(1);
      const [url, init] = mockFetch.mock.calls[0];
      expect(url).toContain('/auth/google');
      const parsedBody = JSON.parse(init.body as string);
      expect(parsedBody).toEqual({
        idToken: 'google-id-token-abc',
        password: 'MyPass123!',
      });
    });

    it('omits password when whitespace-only password is passed and preserves exact non-empty password characters', async () => {
      const mockFetch = vi.fn().mockResolvedValue({
        ok: true,
        json: async () => ({
          success: true,
          data: {
            accessToken: 'jwt-access-token',
            email: 'user@example.com',
            username: 'user1',
            role: 'USER',
            message: 'ok',
          },
        }),
      });
      global.fetch = mockFetch;

      await authService.googleLogin('google-id-token-abc', '   ');
      const [, whitespaceInit] = mockFetch.mock.calls[0];
      const whitespaceBody = JSON.parse(whitespaceInit.body as string);
      expect(whitespaceBody).toEqual({ idToken: 'google-id-token-abc' });
      expect('password' in whitespaceBody).toBe(false);

      await authService.googleLogin('google-id-token-abc', '  Pass123!  ');
      const [, paddedInit] = mockFetch.mock.calls[1];
      const paddedBody = JSON.parse(paddedInit.body as string);
      expect(paddedBody).toEqual({
        idToken: 'google-id-token-abc',
        password: '  Pass123!  ',
      });
    });
  });

  describe('GoogleSignInButton 409 password linking challenge', () => {
    it('displays inline password challenge on 409 and keeps idToken strictly in component state (never storage)', async () => {
      const setLocalSpy = vi.spyOn(Storage.prototype, 'setItem');
      const onError = vi.fn();

      mockLoginWithGoogle.mockRejectedValueOnce(
        new ApiError('Password verification required to link Google account', 409)
      );

      render(<GoogleSignInButton safeRedirectUrl="/checkout" onError={onError} />);

      expect(capturedGoogleCallback).toBeTypeOf('function');

      await act(async () => {
        await capturedGoogleCallback!({ credential: 'secret-google-id-token-409' });
      });

      const passwordInput = screen.getByLabelText(/كلمة المرور/i) as HTMLInputElement;
      expect(passwordInput).toBeDefined();
      expect(passwordInput.type).toBe('password');

      // Should not notify parent with a non-empty generic failure message
      expect(onError).not.toHaveBeenCalledWith(expect.stringMatching(/.+/));

      // idToken must NEVER touch localStorage or sessionStorage
      expect(setLocalSpy).not.toHaveBeenCalled();
      expect(localStorage.length).toBe(0);
      expect(sessionStorage.length).toBe(0);
    });

    it('submitting a valid password calls loginWithGoogle(idToken, password) and redirects via router.push', async () => {
      mockLoginWithGoogle
        .mockRejectedValueOnce(
          new ApiError('Password verification required to link Google account', 409)
        )
        .mockResolvedValueOnce({
          accessToken: 'linked-jwt',
          email: 'user@example.com',
          username: 'user1',
          role: 'USER',
          message: 'Linked successfully',
        });

      render(<GoogleSignInButton safeRedirectUrl="/checkout" onError={vi.fn()} />);

      await act(async () => {
        await capturedGoogleCallback!({ credential: 'token-to-link-123' });
      });

      const passwordInput = screen.getByLabelText(/كلمة المرور/i);
      fireEvent.change(passwordInput, { target: { value: 'MyPass123!' } });

      const submitBtn = screen.getByRole('button', { name: /تأكيد وربط الحساب/i });
      await act(async () => {
        fireEvent.click(submitBtn);
      });

      await waitFor(() => {
        expect(mockLoginWithGoogle).toHaveBeenNthCalledWith(1, 'token-to-link-123');
        expect(mockLoginWithGoogle).toHaveBeenNthCalledWith(2, 'token-to-link-123', 'MyPass123!');
        expect(mockPush).toHaveBeenCalledWith('/checkout');
      });
    });

    it('clicking cancel resets challenge state and hides the password input', async () => {
      mockLoginWithGoogle.mockRejectedValueOnce(
        new ApiError('Password verification required', 409)
      );

      render(<GoogleSignInButton safeRedirectUrl="/" onError={vi.fn()} />);

      await act(async () => {
        await capturedGoogleCallback!({ credential: 'token-cancel-123' });
      });

      expect(screen.getByLabelText(/كلمة المرور/i)).toBeDefined();

      const cancelBtn = screen.getByRole('button', { name: /إلغاء/i });
      fireEvent.click(cancelBtn);

      expect(screen.queryByLabelText(/كلمة المرور/i)).toBeNull();
      expect(mockLoginWithGoogle).toHaveBeenCalledTimes(1);
    });

    it('shows error message on 401 password failure and allows retry or cancel without crashing', async () => {
      mockLoginWithGoogle
        .mockRejectedValueOnce(new ApiError('Password verification required', 409))
        .mockRejectedValueOnce(new ApiError('Invalid password', 401))
        .mockResolvedValueOnce({
          accessToken: 'linked-jwt',
          email: 'user@example.com',
          username: 'user1',
          role: 'USER',
          message: 'Linked successfully',
        });

      render(<GoogleSignInButton safeRedirectUrl="/profile" onError={vi.fn()} />);

      await act(async () => {
        await capturedGoogleCallback!({ credential: 'token-retry-123' });
      });

      const passwordInput = screen.getByLabelText(/كلمة المرور/i);
      fireEvent.change(passwordInput, { target: { value: 'WrongPass!' } });

      const submitBtn = screen.getByRole('button', { name: /تأكيد وربط الحساب/i });
      await act(async () => {
        fireEvent.click(submitBtn);
      });

      await waitFor(() => {
        const alert = screen.getByRole('alert');
        expect(alert.textContent).toMatch(/كلمة المرور غير صحيحة/);
      });

      // Challenge form remains mounted for retry or cancel
      expect(screen.getByLabelText(/كلمة المرور/i)).toBeDefined();
      expect(screen.getByRole('button', { name: /إلغاء/i })).toBeDefined();

      // Retry with correct password
      fireEvent.change(screen.getByLabelText(/كلمة المرور/i), {
        target: { value: 'CorrectPass123!' },
      });
      await act(async () => {
        fireEvent.click(screen.getByRole('button', { name: /تأكيد وربط الحساب/i }));
      });

      await waitFor(() => {
        expect(mockLoginWithGoogle).toHaveBeenNthCalledWith(3, 'token-retry-123', 'CorrectPass123!');
        expect(mockPush).toHaveBeenCalledWith('/profile');
      });
    });

    it('shows client validation error for whitespace-only password without calling loginWithGoogle', async () => {
      mockLoginWithGoogle.mockRejectedValueOnce(
        new ApiError('Password verification required to link Google account', 409)
      );

      render(<GoogleSignInButton safeRedirectUrl="/checkout" onError={vi.fn()} />);

      await act(async () => {
        await capturedGoogleCallback!({ credential: 'token-whitespace-123' });
      });

      const passwordInput = screen.getByLabelText(/كلمة المرور/i);
      expect(document.activeElement).toBe(passwordInput);

      fireEvent.change(passwordInput, { target: { value: '   ' } });

      await act(async () => {
        fireEvent.click(screen.getByRole('button', { name: /تأكيد وربط الحساب/i }));
      });

      const alert = screen.getByRole('alert');
      expect(alert.textContent).toContain('يرجى إدخال كلمة المرور للمتابعة.');
      expect(mockLoginWithGoogle).toHaveBeenCalledTimes(1);
    });

    it('shows Arabic 423 lockout message inside challenge and disables buttons while verifying', async () => {
      let rejectLockout!: (reason?: unknown) => void;
      const pendingLockoutPromise = new Promise<never>((_, reject) => {
        rejectLockout = reject;
      });

      mockLoginWithGoogle
        .mockRejectedValueOnce(new ApiError('Password verification required', 409))
        .mockReturnValueOnce(pendingLockoutPromise);

      render(<GoogleSignInButton safeRedirectUrl="/checkout" onError={vi.fn()} />);

      await act(async () => {
        await capturedGoogleCallback!({ credential: 'token-lockout-123' });
      });

      const passwordInput = screen.getByLabelText(/كلمة المرور/i) as HTMLInputElement;
      fireEvent.change(passwordInput, { target: { value: 'WrongPass123!' } });

      const submitBtn = screen.getByRole('button', { name: /تأكيد وربط الحساب/i }) as HTMLButtonElement;
      const cancelBtn = screen.getByRole('button', { name: /إلغاء/i }) as HTMLButtonElement;

      // Rapid double click within same tick should only trigger one request
      act(() => {
        fireEvent.click(submitBtn);
        fireEvent.click(submitBtn);
      });

      expect(mockLoginWithGoogle).toHaveBeenCalledTimes(2);
      expect(submitBtn.disabled).toBe(true);
      expect(cancelBtn.disabled).toBe(true);
      expect(passwordInput.disabled).toBe(true);

      await act(async () => {
        rejectLockout(new ApiError('Account temporarily locked', 423));
      });

      await waitFor(() => {
        const alert = screen.getByRole('alert');
        expect(alert.textContent).toContain(
          'تم قفل الحساب مؤقتاً بسبب تكرار المحاولات الخاطئة. يرجى المحاولة لاحقاً.'
        );
      });

      expect((screen.getByRole('button', { name: /تأكيد وربط الحساب/i }) as HTMLButtonElement).disabled).toBe(false);
    });

    it('does not trigger outer form onSubmit when pressing Enter or clicking submit/cancel inside the challenge', async () => {
      const outerSubmit = vi.fn((e: React.FormEvent) => e.preventDefault());

      mockLoginWithGoogle
        .mockRejectedValueOnce(new ApiError('Password verification required', 409))
        .mockRejectedValueOnce(new ApiError('Invalid password', 401))
        .mockRejectedValueOnce(new ApiError('Invalid password', 401));

      render(
        <form onSubmit={outerSubmit}>
          <GoogleSignInButton safeRedirectUrl="/checkout" onError={vi.fn()} />
        </form>
      );

      await act(async () => {
        await capturedGoogleCallback!({ credential: 'token-nested-form-123' });
      });

      const passwordInput = screen.getByLabelText(/كلمة المرور/i);
      fireEvent.change(passwordInput, { target: { value: 'Pass123!' } });

      await act(async () => {
        fireEvent.keyDown(passwordInput, { key: 'Enter', code: 'Enter' });
      });

      await waitFor(() => {
        expect(mockLoginWithGoogle).toHaveBeenCalledTimes(2);
      });
      expect(outerSubmit).not.toHaveBeenCalled();

      await act(async () => {
        fireEvent.click(screen.getByRole('button', { name: /تأكيد وربط الحساب/i }));
      });
      expect(outerSubmit).not.toHaveBeenCalled();

      fireEvent.click(screen.getByRole('button', { name: /إلغاء/i }));
      expect(outerSubmit).not.toHaveBeenCalled();
    });
  });

  describe('RegisterPage 403 reserved email handling', () => {
    it('displays a clear Arabic error when registration returns 403', async () => {
      mockRegister.mockRejectedValueOnce(
        new ApiError('Email address is reserved', 403)
      );

      render(<RegisterPage />);

      fireEvent.change(screen.getByLabelText(/اسم المستخدم/i), {
        target: { value: 'test_user' },
      });
      fireEvent.change(screen.getByLabelText(/البريد الإلكتروني/i), {
        target: { value: 'admin@varellion.com' },
      });
      fireEvent.change(screen.getByLabelText(/كلمة المرور \(8 أحرف كحد أدنى\)/i), {
        target: { value: 'StrongPass123!' },
      });
      fireEvent.change(screen.getByLabelText(/تأكيد كلمة المرور/i, { selector: 'input' }), {
        target: { value: 'StrongPass123!' },
      });

      await act(async () => {
        fireEvent.click(screen.getByRole('button', { name: /إنشاء الحساب/i }));
      });

      await waitFor(() => {
        const alert = screen.getByRole('alert');
        expect(alert.textContent).toContain('هذا البريد الإلكتروني محجوز ولا يمكن استخدامه في التسجيل العام.');
      });
    });
  });
});
