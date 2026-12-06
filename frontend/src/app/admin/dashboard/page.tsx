'use client';

import React, { useEffect, useState, useCallback } from 'react';
import Link from 'next/link';
import {
  TrendingUp,
  ShoppingBag,
  Users,
  AlertTriangle,
  RefreshCw,
  Clock,
  Truck,
  CheckCircle2,
  XCircle,
  Package,
  Calendar,
} from 'lucide-react';
import { requestApi } from '@/services/api';
import {
  ApiResponse,
  DashboardSummaryDto,
  SalesAnalyticsDto,
} from '@/types';
import { Skeleton } from '@/components/ui/Skeleton';

// Status labels and styling mapping
const ORDER_STATUS_MAP: Record<
  string,
  { label: string; color: string; bg: string; icon: React.ElementType }
> = {
  PENDING_CUSTOMER_CONFIRMATION: {
    label: 'في انتظار التأكيد',
    color: 'text-amber-400',
    bg: 'bg-amber-400/10 border-amber-400/20',
    icon: Clock,
  },
  CONFIRMED: {
    label: 'تم التأكيد',
    color: 'text-blue-400',
    bg: 'bg-blue-400/10 border-blue-400/20',
    icon: CheckCircle2,
  },
  PREPARING: {
    label: 'قيد التجهيز',
    color: 'text-indigo-400',
    bg: 'bg-indigo-400/10 border-indigo-400/20',
    icon: Package,
  },
  SHIPPED: {
    label: 'تم الشحن',
    color: 'text-purple-400',
    bg: 'bg-purple-400/10 border-purple-400/20',
    icon: Truck,
  },
  DELIVERED: {
    label: 'تم التسليم',
    color: 'text-emerald-400',
    bg: 'bg-emerald-400/10 border-emerald-400/20',
    icon: CheckCircle2,
  },
  DELIVERY_FAILED: {
    label: 'فشل التسليم',
    color: 'text-rose-400',
    bg: 'bg-rose-400/10 border-rose-400/20',
    icon: AlertTriangle,
  },
  CANCELLED: {
    label: 'ملغي',
    color: 'text-zinc-400',
    bg: 'bg-zinc-400/10 border-zinc-400/20',
    icon: XCircle,
  },
  RETURNED: {
    label: 'مرتجع',
    color: 'text-orange-400',
    bg: 'bg-orange-400/10 border-orange-400/20',
    icon: RefreshCw,
  },
};

export default function AdminDashboardPage() {
  const [summary, setSummary] = useState<DashboardSummaryDto | null>(null);
  const [analytics, setAnalytics] = useState<SalesAnalyticsDto | null>(null);
  const [statusStats, setStatusStats] = useState<Record<string, number>>({});
  const [periodDays, setPeriodDays] = useState<number>(30);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const fetchDashboardData = useCallback(async () => {
    try {
      setError(null);
      const [summaryRes, analyticsRes, statsRes] = await Promise.all([
        requestApi<ApiResponse<DashboardSummaryDto>>('/admin/dashboard/summary'),
        requestApi<ApiResponse<SalesAnalyticsDto>>(
          `/admin/dashboard/sales-analytics?days=${periodDays}`
        ),
        requestApi<ApiResponse<Record<string, number>>>(
          '/admin/dashboard/order-status-stats'
        ),
      ]);

      if (summaryRes?.data) setSummary(summaryRes.data);
      if (analyticsRes?.data) setAnalytics(analyticsRes.data);
      if (statsRes?.data) setStatusStats(statsRes.data);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'تعذر تحميل بيانات لوحة التحكم';
      setError(msg);
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, [periodDays]);

  useEffect(() => {
    fetchDashboardData();
  }, [fetchDashboardData]);

  const handleRefresh = () => {
    setRefreshing(true);
    fetchDashboardData();
  };

  const formatCurrency = (val: number | undefined | null) => {
    const num = Number(val ?? 0);
    return `${new Intl.NumberFormat('ar-EG-u-nu-latn', { maximumFractionDigits: 0 }).format(num)} ج.م`;
  };

  const formatNumber = (val: number | undefined | null) => {
    const num = Number(val ?? 0);
    return new Intl.NumberFormat('ar-EG-u-nu-latn').format(num);
  };

  // Find max revenue in timeline for chart bar scaling
  const maxRevenue = Math.max(
    ...(analytics?.timeline?.map((p) => Number(p.revenue)) ?? [1]),
    1
  );

  return (
    <div className="space-y-8" dir="rtl">
      {/* Top Header & Quick Actions */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 border-b border-white/10 pb-6">
        <div>
          <h1 className="text-2xl sm:text-3xl font-bold text-white tracking-tight">
            لوحة الإدارة التنفيذية
          </h1>
          <p className="mt-1 text-xs sm:text-sm text-zinc-400">
            نظرة عامة فورية على أداء المبيعات، ومؤشرات الطلبات ومخزون المنتجات
          </p>
        </div>

        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={handleRefresh}
            disabled={refreshing || loading}
            aria-label="تحديث البيانات"
            className="inline-flex items-center gap-2 px-3.5 py-2 text-xs font-semibold rounded-lg border border-white/10 bg-[#161920] text-zinc-300 hover:text-white hover:bg-white/5 hover:border-white/20 transition-all disabled:opacity-50"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${refreshing ? 'animate-spin' : ''}`} />
            تحديث
          </button>
          <Link
            href="/admin/orders"
            className="inline-flex items-center gap-1.5 px-4 py-2 text-xs font-bold rounded-lg bg-[#C5A059] text-[#090A0C] hover:bg-[#D4BC9A] transition-colors shadow-xs"
          >
            <ShoppingBag className="w-3.5 h-3.5" />
            إدارة الطلبات
          </Link>
        </div>
      </div>

      {/* Error Alert */}
      {error && (
        <div
          role="alert"
          className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-300 flex items-center justify-between"
        >
          <span>{error}</span>
          <button
            type="button"
            onClick={handleRefresh}
            className="text-xs underline hover:text-white font-bold"
          >
            إعادة المحاولة
          </button>
        </div>
      )}

      {/* KPI Cards Grid */}
      {loading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {Array.from({ length: 4 }).map((_, index) => (
            <Skeleton key={index} className="h-32 rounded-xl bg-[#161920]/80" />
          ))}
        </div>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {/* Total Revenue */}
          <section className="relative overflow-hidden rounded-xl border border-white/10 bg-[#111317] p-5 shadow-xs">
            <div className="flex items-center justify-between text-zinc-400">
              <span className="text-xs font-semibold tracking-wider">إجمالي الإيرادات المكتملة</span>
              <div className="p-2 rounded-lg bg-[#C5A059]/10 text-[#C5A059]">
                <TrendingUp className="w-4 h-4" />
              </div>
            </div>
            <p className="mt-3 text-2xl font-bold text-white tabular-nums">
              {formatCurrency(summary?.totalRevenue)}
            </p>
            <p className="mt-1 text-xs text-zinc-500">من إجمالي الطلبات المكتملة والمسلّمة</p>
          </section>

          {/* Total Orders */}
          <section className="relative overflow-hidden rounded-xl border border-white/10 bg-[#111317] p-5 shadow-xs">
            <div className="flex items-center justify-between text-zinc-400">
              <span className="text-xs font-semibold tracking-wider">إجمالي الطلبات</span>
              <div className="p-2 rounded-lg bg-blue-500/10 text-blue-400">
                <ShoppingBag className="w-4 h-4" />
              </div>
            </div>
            <p className="mt-3 text-2xl font-bold text-white tabular-nums">
              {formatNumber(summary?.totalOrders)}
            </p>
            <div className="mt-2 flex items-center gap-3 text-xs text-zinc-400">
              <span className="text-amber-400 font-medium tabular-nums">
                {formatNumber(summary?.pendingOrders)} قيد الانتظار
              </span>
              <span>•</span>
              <span className="text-emerald-400 font-medium tabular-nums">
                {formatNumber(summary?.deliveredOrders)} تم التسليم
              </span>
            </div>
          </section>

          {/* Total Customers */}
          <section className="relative overflow-hidden rounded-xl border border-white/10 bg-[#111317] p-5 shadow-xs">
            <div className="flex items-center justify-between text-zinc-400">
              <span className="text-xs font-semibold tracking-wider">قاعدة العملاء</span>
              <div className="p-2 rounded-lg bg-indigo-500/10 text-indigo-400">
                <Users className="w-4 h-4" />
              </div>
            </div>
            <p className="mt-3 text-2xl font-bold text-white tabular-nums">
              {formatNumber(summary?.totalCustomers)}
            </p>
            <Link
              href="/admin/customers"
              className="mt-2 inline-flex items-center text-xs text-[#C5A059] hover:underline"
            >
              عرض سجل العملاء ←
            </Link>
          </section>

          {/* Low Stock Alert */}
          <section className="relative overflow-hidden rounded-xl border border-white/10 bg-[#111317] p-5 shadow-xs">
            <div className="flex items-center justify-between text-zinc-400">
              <span className="text-xs font-semibold tracking-wider">منتجات أوشكت على النفاد</span>
              <div
                className={`p-2 rounded-lg ${
                  (summary?.lowStockProductsCount ?? 0) > 0
                    ? 'bg-rose-500/10 text-rose-400'
                    : 'bg-emerald-500/10 text-emerald-400'
                }`}
              >
                <AlertTriangle className="w-4 h-4" />
              </div>
            </div>
            <p className="mt-3 text-2xl font-bold text-white tabular-nums">
              {formatNumber(summary?.lowStockProductsCount)}
            </p>
            <p className="mt-1 text-xs text-zinc-500">
              {(summary?.lowStockProductsCount ?? 0) > 0
                ? 'مخزون أقل من 5 قطع بحاجة لتجديد'
                : 'المخزون في مستوى آمن ومستقر'}
            </p>
          </section>
        </div>
      )}

      {/* Sales Analytics Chart & Trend Section */}
      <section className="rounded-xl border border-white/10 bg-[#111317] p-6 shadow-sm space-y-6">
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
          <div>
            <div className="flex items-center gap-2">
              <Calendar className="w-4 h-4 text-[#C5A880]" />
              <h2 className="text-lg font-bold text-white">مؤشر المبيعات والطلبات اليومية</h2>
            </div>
            <p className="text-xs text-zinc-400 mt-1">
              إجمالي الفترة:{' '}
              <span className="font-bold text-white">
                {formatCurrency(analytics?.totalPeriodRevenue)}
              </span>{' '}
              عبر{' '}
              <span className="font-bold text-white">
                {formatNumber(analytics?.totalPeriodOrders)} طلب
              </span>
            </p>
          </div>

          {/* Period Selector Tabs */}
          <div className="inline-flex rounded-lg border border-white/10 bg-[#161920] p-1 self-start sm:self-auto">
            {[7, 14, 30].map((days) => (
              <button
                key={days}
                type="button"
                onClick={() => setPeriodDays(days)}
                className={`px-3 py-1.5 text-xs font-semibold rounded-md transition-colors ${
                  periodDays === days
                    ? 'bg-[#C5A880] text-[#090A0C]'
                    : 'text-zinc-400 hover:text-white'
                }`}
              >
                آخر {days} يوم
              </button>
            ))}
          </div>
        </div>

        {/* Visual Bar Chart */}
        {loading ? (
          <Skeleton className="h-56 rounded-lg bg-[#161920]/80" />
        ) : !analytics?.timeline || analytics.timeline.length === 0 ? (
          <div className="h-44 flex items-center justify-center text-sm text-zinc-500">
            لا توجد بيانات مبيعات مسجلة خلال هذه الفترة
          </div>
        ) : (
          <div className="space-y-4">
            <div className="h-48 flex items-end gap-1 sm:gap-2 pt-6 border-b border-white/10">
              {analytics.timeline.map((point) => {
                const heightPercent = Math.max(
                  Math.round((Number(point.revenue) / maxRevenue) * 100),
                  point.revenue > 0 ? 6 : 2
                );
                return (
                  <div
                    key={point.date}
                    className="flex-1 flex flex-col items-center group relative h-full justify-end"
                  >
                    {/* Tooltip on Hover */}
                    <div className="absolute -top-12 z-20 hidden group-hover:flex flex-col items-center pointer-events-none">
                      <div className="bg-[#1A1D24] text-white text-[10px] px-2.5 py-1 rounded shadow-lg border border-white/10 whitespace-nowrap">
                        <p className="font-bold">{formatCurrency(point.revenue)}</p>
                        <p className="text-zinc-400">
                          {point.ordersCount} طلب • {point.date}
                        </p>
                      </div>
                      <div className="w-2 h-2 bg-[#1A1D24] rotate-45 -mt-1 border-r border-b border-white/10" />
                    </div>

                    {/* Bar */}
                    <div
                      style={{ height: `${heightPercent}%` }}
                      className={`w-full rounded-t transition-all duration-300 ${
                        point.revenue > 0
                          ? 'bg-gradient-to-t from-[#8E7048] to-[#C5A880] group-hover:brightness-125'
                          : 'bg-white/5'
                      }`}
                    />
                  </div>
                );
              })}
            </div>

            {/* Timeline X-Axis Dates */}
            <div className="flex justify-between text-[11px] text-zinc-500 px-1 font-mono">
              <span>{analytics.timeline[0]?.date}</span>
              <span>{analytics.timeline[Math.floor(analytics.timeline.length / 2)]?.date}</span>
              <span>{analytics.timeline[analytics.timeline.length - 1]?.date}</span>
            </div>
          </div>
        )}
      </section>

      {/* Order Status Distribution Grid */}
      <section className="rounded-xl border border-white/10 bg-[#111317] p-6 shadow-sm space-y-4">
        <div className="flex items-center justify-between">
          <h2 className="text-lg font-bold text-white">توزيع حالات الطلبات</h2>
          <Link
            href="/admin/orders"
            className="text-xs text-[#C5A880] hover:underline font-semibold"
          >
            عرض كافة الطلبات ←
          </Link>
        </div>

        {loading ? (
          <div className="grid gap-3 grid-cols-2 sm:grid-cols-4">
            {Array.from({ length: 8 }).map((_, i) => (
              <Skeleton key={i} className="h-20 rounded-lg bg-[#161920]/80" />
            ))}
          </div>
        ) : (
          <div className="grid gap-3 grid-cols-2 sm:grid-cols-4">
            {Object.entries(ORDER_STATUS_MAP).map(([statusKey, meta]) => {
              const count = statusStats[statusKey] ?? 0;
              const IconComponent = meta.icon;
              return (
                <div
                  key={statusKey}
                  className={`p-4 rounded-xl border ${meta.bg} flex items-center justify-between transition-transform hover:-translate-y-0.5`}
                >
                  <div className="min-w-0">
                    <p className="text-xs text-zinc-400 truncate">{meta.label}</p>
                    <p className={`mt-1 text-xl font-black ${meta.color}`}>
                      {formatNumber(count)}
                    </p>
                  </div>
                  <div className={`p-2 rounded-lg bg-white/5 ${meta.color}`}>
                    <IconComponent className="w-4 h-4" />
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </section>
    </div>
  );
}
