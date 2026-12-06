import { render, screen } from '@testing-library/react';
import { describe, it, expect, vi } from 'vitest';
import AdminLayout from '@/app/admin/layout';

vi.mock('@/components/auth/AdminGuard', () => ({
  AdminGuard: ({ children }: { children: React.ReactNode }) => <div>{children}</div>,
}));

vi.mock('next/navigation', () => ({
  usePathname: () => '/admin/orders',
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
}));

vi.mock('@/context/AuthContext', () => ({
  useAuth: () => ({
    user: { email: 'admin@varellion.com', username: 'admin', role: 'ADMIN' },
    isAuthenticated: true,
    isLoading: false,
    logout: vi.fn(),
  }),
}));

describe('AdminLayout & Navigation Shell', () => {
  it('renders persistent navigation links for all management domains', () => {
    render(
      <AdminLayout>
        <div data-testid="page-child">Orders Content</div>
      </AdminLayout>
    );

    expect(screen.getAllByText(/لوحة المؤشرات/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/إدارة الطلبات/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/كتالوج المنتجات/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/أقسام المتجر/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/سجل العملاء/i).length).toBeGreaterThan(0);
    expect(screen.getByTestId('page-child')).toBeDefined();
  });
});
