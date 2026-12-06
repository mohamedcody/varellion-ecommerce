'use client';

import React, { useEffect, useState, useCallback, useRef } from 'react';
import {
  Users,
  Search,
  ChevronLeft,
  ChevronRight,
  ShieldCheck,
  ShieldAlert,
  MapPin,
  ShoppingBag,
  CreditCard,
  Calendar,
  Eye,
  RefreshCw,
  X,
  Phone,
  Mail,
  User,
} from 'lucide-react';
import { requestApi } from '@/services/api';
import {
  ApiResponse,
  AdminCustomerSummaryDto,
  PagedAdminCustomersResponse,
  AdminCustomerDetailDto,
  ToggleStatusRequest,
} from '@/types';
import { Input } from '@/components/ui/Input';
import { Skeleton } from '@/components/ui/Skeleton';
import { Dialog } from '@/components/ui/Dialog';

export default function AdminCustomersPage() {
  const [customers, setCustomers] = useState<AdminCustomerSummaryDto[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [page, setPage] = useState(0);
  const [limit] = useState(20);
  const [search, setSearch] = useState('');
  const [debouncedSearch, setDebouncedSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Status toggle & feedback
  const [togglingId, setTogglingId] = useState<string | null>(null);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);
  const [customerToToggle, setCustomerToToggle] = useState<AdminCustomerSummaryDto | null>(null);
  const [toggleError, setToggleError] = useState<string | null>(null);

  // Customer detail modal state
  const [selectedCustomerId, setSelectedCustomerId] = useState<string | null>(null);
  const [customerDetail, setCustomerDetail] = useState<AdminCustomerDetailDto | null>(null);
  const [loadingDetail, setLoadingDetail] = useState(false);
  const [isDetailOpen, setIsDetailOpen] = useState(false);

  // Debounce search input by 400ms
  useEffect(() => {
    const handler = setTimeout(() => {
      setDebouncedSearch(search.trim());
      setPage(0); // Reset to first page on search
    }, 400);
    return () => clearTimeout(handler);
  }, [search]);

  // Fetch paginated customers from backend
  const fetchCustomers = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const searchParam = debouncedSearch ? `&search=${encodeURIComponent(debouncedSearch)}` : '';
      const endpoint = `/admin/customers?page=${page}&limit=${limit}${searchParam}`;
      const res = await requestApi<ApiResponse<PagedAdminCustomersResponse>>(endpoint);

      if (res?.data) {
        setCustomers(res.data.customers || []);
        setTotalElements(res.data.totalElements || 0);
        setTotalPages(Math.max(1, res.data.totalPages || 1));
      }
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'تعذر تحميل بيانات العملاء';
      setError(msg);
    } finally {
      setLoading(false);
    }
  }, [page, limit, debouncedSearch]);

  useEffect(() => {
    fetchCustomers();
  }, [fetchCustomers]);

  // Open Customer Detail Modal
  const handleOpenDetail = async (customerId: string) => {
    setSelectedCustomerId(customerId);
    setIsDetailOpen(true);
    setLoadingDetail(true);
    try {
      const res = await requestApi<ApiResponse<AdminCustomerDetailDto>>(`/admin/customers/${customerId}`);
      if (res?.data) {
        setCustomerDetail(res.data);
      }
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'تعذر تحميل تفاصيل العميل';
      setError(msg);
    } finally {
      setLoadingDetail(false);
    }
  };

  // Request toggle active/ban status via Dialog
  const requestToggleStatus = (customer: AdminCustomerSummaryDto) => {
    setCustomerToToggle(customer);
    setToggleError(null);
  };

  const handleConfirmToggle = async () => {
    if (!customerToToggle) return;
    const customer = customerToToggle;
    const newStatus = !customer.isActive;

    setTogglingId(customer.customerId);
    setActionSuccess(null);
    setToggleError(null);
    try {
      await requestApi<ApiResponse<AdminCustomerDetailDto>>(
        `/admin/customers/${customer.customerId}/status`,
        {
          method: 'PATCH',
          body: JSON.stringify({ isActive: newStatus } as ToggleStatusRequest),
        }
      );

      // Update in local state immediately
      setCustomers((prev) =>
        prev.map((c) =>
          c.customerId === customer.customerId ? { ...c, isActive: newStatus } : c
        )
      );
      if (customerDetail?.customerId === customer.customerId) {
        setCustomerDetail((prev) => (prev ? { ...prev, isActive: newStatus } : null));
      }

      setActionSuccess(
        newStatus
          ? `تم تفعيل حساب العميل "${customer.fullName}" بنجاح`
          : `تم تجميد حساب العميل "${customer.fullName}" بنجاح`
      );
      setTimeout(() => setActionSuccess(null), 4000);
      setCustomerToToggle(null);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'فشل تغيير حالة العميل';
      setToggleError(msg);
    } finally {
      setTogglingId(null);
    }
  };

  const formatCurrency = (val: number | undefined | null) => {
    const num = Number(val ?? 0);
    return `${new Intl.NumberFormat('ar-EG-u-nu-latn', { maximumFractionDigits: 0 }).format(num)} ج.م`;
  };

  const formatNumber = (val: number | undefined | null) => {
    return new Intl.NumberFormat('ar-EG-u-nu-latn').format(Number(val ?? 0));
  };

  const formatDate = (isoString?: string) => {
    if (!isoString) return '—';
    try {
      const d = new Date(isoString);
      return d.toLocaleDateString('ar-EG', {
        year: 'numeric',
        month: 'short',
        day: 'numeric',
      });
    } catch {
      return isoString;
    }
  };

  return (
    <div className="space-y-6" dir="rtl">
      {/* Header and Controls */}
      <div className="flex flex-col gap-4 border-b border-white/10 pb-6 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <div className="flex items-center gap-2">
            <Users className="w-5 h-5 text-[#C5A880]" />
            <h1 className="text-2xl sm:text-3xl font-black text-white tracking-wide">
              سجل حسابات العملاء
            </h1>
          </div>
          <p className="mt-1 text-sm text-[#9CA3AF]">
            إجمالي المسجلين:{' '}
            <span className="font-bold text-white">{formatNumber(totalElements)}</span> عميل
            • إدارة البروفايلات، الأرصدة، وتجميد الحسابات
          </p>
        </div>

        {/* Server Search Input */}
        <div className="relative w-full sm:w-80">
          <Input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="ابحث بالاسم أو الهاتف أو البريد..."
            aria-label="البحث عن عميل"
            className="w-full pl-9 pr-9 bg-[#111317] border-white/10 text-white placeholder:text-zinc-500 focus:border-[#C5A880]"
          />
          <Search className="absolute right-3 top-1/2 -translate-y-1/2 w-4 h-4 text-zinc-500 pointer-events-none" />
          {search && (
            <button
              type="button"
              onClick={() => setSearch('')}
              className="absolute left-3 top-1/2 -translate-y-1/2 text-zinc-500 hover:text-white"
              aria-label="مسح البحث"
            >
              <X className="w-3.5 h-3.5" />
            </button>
          )}
        </div>
      </div>

      {/* Success Banner */}
      {actionSuccess && (
        <div
          role="status"
          className="rounded-xl border border-emerald-500/30 bg-emerald-500/10 p-3.5 text-sm text-emerald-300 flex items-center gap-2"
        >
          <ShieldCheck className="w-4 h-4 shrink-0 text-emerald-400" />
          <span>{actionSuccess}</span>
        </div>
      )}

      {/* Error Alert */}
      {error && (
        <div
          role="alert"
          className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-300 flex items-center justify-between"
        >
          <span>{error}</span>
          <button
            type="button"
            onClick={fetchCustomers}
            className="text-xs font-bold underline hover:text-white"
          >
            إعادة المحاولة
          </button>
        </div>
      )}

      {/* Customers Table / Loading / Empty */}
      {loading ? (
        <div className="space-y-3" aria-label="جارٍ تحميل العملاء">
          {Array.from({ length: 6 }).map((_, index) => (
            <Skeleton key={index} className="h-16 rounded-xl bg-[#161920]/80" />
          ))}
        </div>
      ) : customers.length === 0 ? (
        <div className="rounded-xl border border-white/10 bg-[#111317] p-12 text-center text-zinc-400 space-y-2">
          <Users className="w-10 h-10 mx-auto text-zinc-600 mb-2" />
          <p className="font-semibold text-white">لا توجد بيانات عملاء مطابقة للبحث</p>
          <p className="text-xs text-zinc-500">
            جرب البحث باستخدام اسم آخر أو رقم الهاتف أو البريد الإلكتروني
          </p>
        </div>
      ) : (
        <div className="overflow-hidden rounded-xl border border-white/10 bg-[#111317] shadow-sm">
          <div className="overflow-x-auto">
            <table className="w-full text-right text-sm">
              <thead className="bg-[#161920] border-b border-white/10 text-xs font-bold text-zinc-400">
                <tr>
                  <th scope="col" className="py-3.5 px-4">العميل</th>
                  <th scope="col" className="py-3.5 px-4">بيانات التواصل</th>
                  <th scope="col" className="py-3.5 px-4">المحافظة والمنطقة</th>
                  <th scope="col" className="py-3.5 px-4">الطلبات والإنفاق</th>
                  <th scope="col" className="py-3.5 px-4 text-center">الحالة</th>
                  <th scope="col" className="py-3.5 px-4 text-center">الإجراءات</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/5 text-zinc-200">
                {customers.map((customer) => {
                  const isToggling = togglingId === customer.customerId;
                  return (
                    <tr
                      key={customer.customerId}
                      className="hover:bg-white/[0.02] transition-colors"
                    >
                      {/* Customer Identity */}
                      <td className="py-4 px-4 min-w-[180px]">
                        <div className="flex items-center gap-3">
                          <div className="w-9 h-9 rounded-full bg-[#C5A880]/15 text-[#C5A880] font-bold text-xs flex items-center justify-center shrink-0 border border-[#C5A880]/20">
                            {customer.fullName ? customer.fullName.charAt(0).toUpperCase() : 'U'}
                          </div>
                          <div className="min-w-0">
                            <p className="font-bold text-white truncate">
                              {customer.fullName || 'عميل بدون اسم'}
                            </p>
                            <p className="text-[11px] text-zinc-500 font-mono truncate">
                              ID: {customer.customerId.slice(0, 8)}...
                            </p>
                          </div>
                        </div>
                      </td>

                      {/* Contact Info */}
                      <td className="py-4 px-4 min-w-[180px] text-xs space-y-1">
                        <div className="flex items-center gap-1.5 text-zinc-300">
                          <Mail className="w-3.5 h-3.5 text-zinc-500 shrink-0" />
                          <span className="truncate">{customer.email || '—'}</span>
                        </div>
                        <div className="flex items-center gap-1.5 text-zinc-400 font-mono" dir="ltr">
                          <Phone className="w-3.5 h-3.5 text-zinc-500 shrink-0" />
                          <span>{customer.phoneNumber || '—'}</span>
                        </div>
                      </td>

                      {/* Location */}
                      <td className="py-4 px-4 text-xs text-zinc-300 min-w-[140px]">
                        {customer.governorate ? (
                          <div className="flex items-center gap-1.5">
                            <MapPin className="w-3.5 h-3.5 text-zinc-500 shrink-0" />
                            <span>
                              {customer.governorate}
                              {customer.cityArea ? ` - ${customer.cityArea}` : ''}
                            </span>
                          </div>
                        ) : (
                          <span className="text-zinc-500">لم يحدد عنوان</span>
                        )}
                      </td>

                      {/* Orders & Spending */}
                      <td className="py-4 px-4 min-w-[140px]">
                        <p className="font-bold text-[#C5A880]">
                          {formatCurrency(customer.totalSpent)}
                        </p>
                        <p className="text-[11px] text-zinc-400">
                          {formatNumber(customer.totalOrders)} طلبات مسجلة
                        </p>
                      </td>

                      {/* Active Status Badge */}
                      <td className="py-4 px-4 text-center">
                        {customer.isActive ? (
                          <span className="inline-flex items-center gap-1 px-2.5 py-1 text-[11px] font-semibold rounded-full bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
                            <ShieldCheck className="w-3 h-3" />
                            نشط
                          </span>
                        ) : (
                          <span className="inline-flex items-center gap-1 px-2.5 py-1 text-[11px] font-semibold rounded-full bg-rose-500/10 text-rose-400 border border-rose-500/20">
                            <ShieldAlert className="w-3 h-3" />
                            موقوف
                          </span>
                        )}
                      </td>

                      {/* Actions */}
                      <td className="py-4 px-4 text-center">
                        <div className="flex items-center justify-center gap-2">
                          {/* View Detail Button */}
                          <button
                            type="button"
                            onClick={() => handleOpenDetail(customer.customerId)}
                            className="p-1.5 rounded-lg border border-white/10 bg-[#161920] text-zinc-300 hover:text-white hover:border-white/20 transition-colors"
                            aria-label={`عرض تفاصيل ${customer.fullName}`}
                            title="عرض التفاصيل الكاملة"
                          >
                            <Eye className="w-4 h-4" />
                          </button>

                          {/* Status Toggle Button */}
                          <button
                            type="button"
                            onClick={() => requestToggleStatus(customer)}
                            disabled={isToggling}
                            className={`px-2.5 py-1 text-xs font-semibold rounded-lg border transition-all ${
                              customer.isActive
                                ? 'border-rose-500/30 text-rose-400 hover:bg-rose-500/10'
                                : 'border-emerald-500/30 text-emerald-400 hover:bg-emerald-500/10'
                            } disabled:opacity-50`}
                          >
                            {isToggling ? (
                              <RefreshCw className="w-3.5 h-3.5 animate-spin" />
                            ) : customer.isActive ? (
                              'تجميد'
                            ) : (
                              'تفعيل'
                            )}
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>

          {/* Pagination Controls Footer */}
          <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 p-4 border-t border-white/10 bg-[#161920]/60 text-xs text-zinc-400">
            <div>
              عرض صفحة <span className="font-bold text-white">{page + 1}</span> من{' '}
              <span className="font-bold text-white">{totalPages}</span> (إجمالي{' '}
              {formatNumber(totalElements)} عميل)
            </div>

            <div className="flex items-center gap-2 self-end sm:self-auto">
              <button
                type="button"
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                disabled={page === 0 || loading}
                className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg border border-white/10 bg-[#111317] text-zinc-300 hover:text-white hover:border-white/20 disabled:opacity-40 transition-colors"
              >
                <ChevronRight className="w-4 h-4" />
                السابق
              </button>
              <button
                type="button"
                onClick={() => setPage((p) => Math.min(totalPages - 1, p + 1))}
                disabled={page >= totalPages - 1 || loading}
                className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg border border-white/10 bg-[#111317] text-zinc-300 hover:text-white hover:border-white/20 disabled:opacity-40 transition-colors"
              >
                التالي
                <ChevronLeft className="w-4 h-4" />
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Customer Detail Dialog */}
      <Dialog
        isOpen={isDetailOpen}
        onClose={() => {
          setIsDetailOpen(false);
          setCustomerDetail(null);
        }}
        title="ملف العميل الكامل"
        description="بيانات الحساب، عنوان الشحن المعتمد، ومؤشرات الشراء التاريخية"
        className="bg-[#111317] border-white/10 text-white max-w-lg"
      >
        {loadingDetail ? (
          <div className="space-y-4 py-4">
            <Skeleton className="h-12 rounded-lg bg-[#161920]" />
            <Skeleton className="h-24 rounded-lg bg-[#161920]" />
            <Skeleton className="h-20 rounded-lg bg-[#161920]" />
          </div>
        ) : customerDetail ? (
          <div className="space-y-6 pt-2 text-sm text-zinc-300" dir="rtl">
            {/* Profile Overview Header */}
            <div className="flex items-center justify-between p-4 rounded-xl border border-white/10 bg-[#161920]">
              <div className="flex items-center gap-3">
                <div className="w-12 h-12 rounded-full bg-[#C5A880]/15 text-[#C5A880] font-black text-lg flex items-center justify-center border border-[#C5A880]/20">
                  {customerDetail.fullName ? customerDetail.fullName.charAt(0).toUpperCase() : 'U'}
                </div>
                <div>
                  <h3 className="font-bold text-base text-white">{customerDetail.fullName}</h3>
                  <p className="text-xs text-zinc-400 font-mono">
                    ID: {customerDetail.customerId}
                  </p>
                </div>
              </div>
              <div>
                {customerDetail.isActive ? (
                  <span className="px-2.5 py-1 text-xs font-bold rounded-full bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
                    نشط
                  </span>
                ) : (
                  <span className="px-2.5 py-1 text-xs font-bold rounded-full bg-rose-500/10 text-rose-400 border border-rose-500/20">
                    موقوف
                  </span>
                )}
              </div>
            </div>

            {/* Contact Details */}
            <div className="space-y-2">
              <h4 className="text-xs font-bold text-zinc-400 tracking-wider">بيانات الاتصال</h4>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div className="p-3 rounded-lg border border-white/5 bg-[#161920]/60 space-y-1">
                  <span className="text-[11px] text-zinc-500 flex items-center gap-1">
                    <Mail className="w-3 h-3" /> البريد الإلكتروني
                  </span>
                  <p className="font-semibold text-white truncate text-xs">
                    {customerDetail.email || 'غير مسجل'}
                  </p>
                </div>
                <div className="p-3 rounded-lg border border-white/5 bg-[#161920]/60 space-y-1">
                  <span className="text-[11px] text-zinc-500 flex items-center gap-1">
                    <Phone className="w-3 h-3" /> رقم الهاتف
                  </span>
                  <p className="font-semibold text-white font-mono text-xs" dir="ltr">
                    {customerDetail.phoneNumber || 'غير مسجل'}
                  </p>
                </div>
              </div>
            </div>

            {/* Address Details */}
            <div className="space-y-2">
              <h4 className="text-xs font-bold text-zinc-400 tracking-wider">عنوان التوصيل المسجل</h4>
              <div className="p-3.5 rounded-lg border border-white/5 bg-[#161920]/60 space-y-1.5 text-xs">
                <div className="flex items-center gap-1.5 text-zinc-300 font-medium">
                  <MapPin className="w-4 h-4 text-[#C5A880] shrink-0" />
                  <span>
                    {customerDetail.governorate || 'المحافظة غير محددة'}
                    {customerDetail.cityArea ? ` - ${customerDetail.cityArea}` : ''}
                  </span>
                </div>
                <p className="text-zinc-400 pr-5">
                  {customerDetail.detailedAddress || 'لا توجد تفاصيل إضافية للعنوان'}
                </p>
              </div>
            </div>

            {/* Financial Performance */}
            <div className="grid grid-cols-2 gap-3">
              <div className="p-3.5 rounded-lg border border-white/5 bg-[#161920]/60">
                <span className="text-[11px] text-zinc-500 flex items-center gap-1">
                  <CreditCard className="w-3 h-3 text-[#C5A880]" /> إجمالي المشتريات
                </span>
                <p className="mt-1 text-base font-black text-[#C5A880]">
                  {formatCurrency(customerDetail.totalSpent)}
                </p>
              </div>
              <div className="p-3.5 rounded-lg border border-white/5 bg-[#161920]/60">
                <span className="text-[11px] text-zinc-500 flex items-center gap-1">
                  <ShoppingBag className="w-3 h-3 text-blue-400" /> عدد الطلبات
                </span>
                <p className="mt-1 text-base font-black text-white">
                  {formatNumber(customerDetail.totalOrders)}
                </p>
              </div>
            </div>

            {/* Account Creation Date */}
            <div className="pt-2 border-t border-white/5 flex items-center justify-between text-xs text-zinc-500">
              <span className="flex items-center gap-1">
                <Calendar className="w-3.5 h-3.5" /> تاريخ التسجيل:
              </span>
              <span>{formatDate(customerDetail.createdAt)}</span>
            </div>
          </div>
        ) : null}
      </Dialog>
      {/* Customer Status Toggle Confirmation Dialog */}
      <Dialog
        isOpen={Boolean(customerToToggle)}
        onClose={() => setCustomerToToggle(null)}
        title={customerToToggle?.isActive ? 'تجميد حساب العميل' : 'تفعيل حساب العميل'}
        description={
          customerToToggle?.isActive
            ? `هل أنت متأكد من تجميد حساب العميل "${customerToToggle.fullName}"؟ لن يتمكن من تسجيل الدخول إلى المتجر.`
            : `هل أنت متأكد من تفعيل حساب العميل "${customerToToggle?.fullName}"؟`
        }
        className="bg-[#111317] border-white/10 text-white max-w-md"
      >
        <div className="space-y-4 pt-4" dir="rtl">
          {toggleError && (
            <div className="p-3 rounded-lg border border-rose-500/30 bg-rose-500/10 text-xs text-rose-300">
              {toggleError}
            </div>
          )}
          <div className="flex items-center justify-end gap-3 pt-2">
            <button
              type="button"
              onClick={() => setCustomerToToggle(null)}
              className="px-4 py-2 rounded-lg border border-white/10 text-xs font-semibold text-zinc-300 hover:text-white hover:bg-white/5 transition-colors"
            >
              إلغاء
            </button>
            <button
              type="button"
              onClick={handleConfirmToggle}
              disabled={Boolean(togglingId)}
              className={`px-4 py-2 rounded-lg text-xs font-bold text-white transition-colors ${
                customerToToggle?.isActive
                  ? 'bg-rose-600 hover:bg-rose-500'
                  : 'bg-emerald-600 hover:bg-emerald-500'
              } disabled:opacity-50 flex items-center gap-2`}
            >
              {togglingId && <RefreshCw className="w-3.5 h-3.5 animate-spin" />}
              <span>{customerToToggle?.isActive ? 'تأكيد التجميد' : 'تأكيد التفعيل'}</span>
            </button>
          </div>
        </div>
      </Dialog>
    </div>
  );
}
