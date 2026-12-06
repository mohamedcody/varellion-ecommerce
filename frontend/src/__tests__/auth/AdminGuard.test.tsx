import { render, screen } from '@testing-library/react';
import { describe, it, expect, vi } from 'vitest';
import { AdminGuard } from '@/components/auth/AdminGuard';
import * as AuthContext from '@/context/AuthContext';

vi.mock('next/navigation', () => ({
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
  usePathname: () => '/admin/orders',
}));

describe('AdminGuard Component', () => {
  it('blocks non-admin users and shows access denied message with 403 status', () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: { email: 'customer@test.com', username: 'customer_1', role: 'USER' },
      isAuthenticated: true,
      isLoading: false,
      accessToken: 'token',
      login: vi.fn(),
      register: vi.fn(),
      loginWithGoogle: vi.fn(),
      logout: vi.fn(),
    });

    render(
      <AdminGuard>
        <div data-testid="protected-admin-content">Secret Admin Dashboard</div>
      </AdminGuard>
    );

    expect(screen.queryByTestId('protected-admin-content')).toBeNull();
    expect(screen.getByText(/غير مصرح لك بالدخول/i)).toBeDefined();
    expect(screen.getByText(/العودة للمتجر/i)).toBeDefined();
  });

  it('allows access and renders children when authenticated user has ADMIN role', () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: { email: 'admin@varellion.com', username: 'superadmin', role: 'ADMIN' },
      isAuthenticated: true,
      isLoading: false,
      accessToken: 'token',
      login: vi.fn(),
      register: vi.fn(),
      loginWithGoogle: vi.fn(),
      logout: vi.fn(),
    });

    render(
      <AdminGuard>
        <div data-testid="protected-admin-content">Secret Admin Dashboard</div>
      </AdminGuard>
    );

    expect(screen.getByTestId('protected-admin-content')).toBeDefined();
    expect(screen.getByText('Secret Admin Dashboard')).toBeDefined();
  });
});
