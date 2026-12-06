import { render, screen, waitFor } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import AdminDashboardPage from '@/app/admin/dashboard/page';
import * as apiModule from '@/services/api';

vi.mock('@/services/api', () => ({
  requestApi: vi.fn(),
}));

describe('AdminDashboardPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('fetches and renders executive KPIs, low stock count, and sales analytics correctly', async () => {
    vi.mocked(apiModule.requestApi).mockImplementation((endpoint: string) => {
      if (endpoint.includes('/admin/dashboard/summary')) {
        return Promise.resolve({
          timestamp: new Date().toISOString(),
          success: true,
          message: 'OK',
          data: {
            totalRevenue: 35000,
            totalOrders: 42,
            pendingOrders: 5,
            deliveredOrders: 37,
            lowStockProductsCount: 4,
            totalCustomers: 19,
          },
        });
      }
      if (endpoint.includes('/admin/dashboard/sales-analytics')) {
        return Promise.resolve({
          timestamp: new Date().toISOString(),
          success: true,
          message: 'OK',
          data: {
            periodDays: 30,
            totalPeriodRevenue: 35000,
            totalPeriodOrders: 42,
            timeline: [
              { date: '2026-11-01', revenue: 5000, ordersCount: 6 },
              { date: '2026-11-02', revenue: 8000, ordersCount: 10 },
            ],
          },
        });
      }
      if (endpoint.includes('/admin/dashboard/order-status-stats')) {
        return Promise.resolve({
          timestamp: new Date().toISOString(),
          success: true,
          message: 'OK',
          data: {
            CONFIRMED: 12,
            DELIVERED: 37,
            CANCELLED: 2,
          },
        });
      }
      return Promise.reject(new Error(`Unknown endpoint: ${endpoint}`));
    });

    render(<AdminDashboardPage />);

    expect(screen.getByText(/لوحة الإدارة التنفيذية/i)).toBeDefined();

    await waitFor(() => {
      // Check low stock count (verifies lowStockProductsCount fix)
      expect(screen.getByText('4')).toBeDefined();
      expect(screen.getByText(/منتجات أوشكت على النفاد/i)).toBeDefined();

      // Check status cards and headings
      expect(screen.getByText(/مؤشر المبيعات والطلبات اليومية/i)).toBeDefined();
      expect(screen.getByText(/توزيع حالات الطلبات/i)).toBeDefined();
    });
  });
});
