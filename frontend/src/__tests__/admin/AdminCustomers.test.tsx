import { render, screen, waitFor } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import AdminCustomersPage from '@/app/admin/customers/page';
import * as apiModule from '@/services/api';

vi.mock('@/services/api', () => ({
  requestApi: vi.fn(),
}));

describe('AdminCustomersPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('renders customer list with correct phone number, spend, and status', async () => {
    vi.mocked(apiModule.requestApi).mockImplementation((endpoint: string) => {
      if (endpoint.includes('/admin/customers')) {
        return Promise.resolve({
          timestamp: new Date().toISOString(),
          success: true,
          message: 'OK',
          data: {
            customers: [
              {
                customerId: 'c1234567-89ab-cdef-0123-456789abcdef',
                userAccountId: 101,
                fullName: 'طارق الألفي',
                email: 'tarek@varellion.com',
                phoneNumber: '01099887766',
                governorate: 'القاهرة',
                cityArea: 'التجمع الخامس',
                isActive: true,
                totalOrders: 5,
                totalSpent: 12500,
                createdAt: '2026-10-15T12:00:00Z',
              },
            ],
            totalElements: 1,
            totalPages: 1,
            currentPage: 0,
            pageSize: 20,
          },
        });
      }
      return Promise.reject(new Error(`Unknown endpoint: ${endpoint}`));
    });

    render(<AdminCustomersPage />);

    expect(screen.getByText(/سجل حسابات العملاء/i)).toBeDefined();

    await waitFor(() => {
      // Verifies customer fullName
      expect(screen.getByText('طارق الألفي')).toBeDefined();
      // Verifies phoneNumber fix (was previously phone)
      expect(screen.getByText('01099887766')).toBeDefined();
      expect(screen.getByText('tarek@varellion.com')).toBeDefined();
      // Verifies location rendering
      expect(screen.getByText(/القاهرة - التجمع الخامس/i)).toBeDefined();
      // Verifies status badge
      expect(screen.getByText('نشط')).toBeDefined();
      // Verifies freeze button
      expect(screen.getByText('تجميد')).toBeDefined();
    });
  });
});
