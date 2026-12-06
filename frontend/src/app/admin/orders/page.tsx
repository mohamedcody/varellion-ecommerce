'use client';

import React, { useState, useEffect, useCallback, useTransition } from 'react';
import Image from 'next/image';
import { Order, OrderStatus, OrderStatusCountDto, PaymentMethod } from '@/types';
import {
  adminOrdersService,
  ORDER_STATUS_META,
  PagedOrdersResponse,
  getPermittedNextStatuses,
} from '@/services/adminOrders';
import { Button } from '@/components/ui/Button';
import { Input } from '@/components/ui/Input';
import { Badge } from '@/components/ui/Badge';
import { Skeleton } from '@/components/ui/Skeleton';
import { Sheet } from '@/components/ui/Sheet';
import { OrderStatusUpdateDialog } from '@/components/admin/OrderStatusUpdateDialog';
import {
  Search,
  RefreshCw,
  AlertCircle,
  PackageCheck,
  ChevronRight,
  ChevronLeft,
  Calendar,
  Phone,
  User,
  MapPin,
  Clock,
  Eye,
  CheckCircle2,
  XCircle,
  Truck,
  Package,
  CreditCard,
  X,
  ArrowUpDown,
  Copy,
  Check,
  ExternalLink,
} from 'lucide-react';

// Status tab definitions with corresponding count keys
const STATUS_TABS: {
  id: OrderStatus | '';
  label: string;
  countKey?: keyof OrderStatusCountDto;
  icon: React.ElementType;
}[] = [
  { id: '', label: 'جميع الطلبات', countKey: 'allOrders', icon: Package },
  {
    id: 'PENDING_CUSTOMER_CONFIRMATION',
    label: 'بانتظار التأكيد',
    countKey: 'pendingConfirmation',
    icon: Clock,
  },
  {
    id: 'CONFIRMED',
    label: 'تم التأكيد',
    countKey: 'confirmed',
    icon: CheckCircle2,
  },
  {
    id: 'PREPARING',
    label: 'قيد التجهيز',
    countKey: 'preparing',
    icon: Package,
  },
  {
    id: 'SHIPPED',
    label: 'مع المندوب',
    countKey: 'shipped',
    icon: Truck,
  },
  {
    id: 'DELIVERED',
    label: 'تم التسليم',
    countKey: 'delivered',
    icon: CheckCircle2,
  },
  {
    id: 'CANCELLED',
    label: 'ملغي',
    countKey: 'cancelled',
    icon: XCircle,
  },
];

function getAdminPaymentMethodLabel(method?: PaymentMethod): string {
  switch (method) {
    case 'CASH_ON_DELIVERY':
      return 'الدفع عند الاستلام';
    case 'CARD':
      return 'بطاقة بنكية (Paymob)';
    case 'INSTAPAY':
      return 'إنستاباي (InstaPay)';
    case 'VODAFONE_CASH':
      return 'فودافون كاش';
    case 'UNKNOWN':
    default:
      return 'غير محدد (سجل تاريخي)';
  }
}

export default function AdminOrdersPage() {
  const [data, setData] = useState<PagedOrdersResponse | null>(null);
  const [statistics, setStatistics] = useState<OrderStatusCountDto | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [isRefreshing, setIsRefreshing] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);
  const [page, setPage] = useState<number>(0);
  const [statusFilter, setStatusFilter] = useState<OrderStatus | ''>('');
  const [searchInput, setSearchInput] = useState<string>('');
  const [debouncedSearch, setDebouncedSearch] = useState<string>('');
  const [sortDirection, setSortDirection] = useState<'DESC' | 'ASC'>('DESC');

  // Detail Drawer state
  const [selectedOrder, setSelectedOrder] = useState<Order | null>(null);
  const [isDrawerOpen, setIsDrawerOpen] = useState<boolean>(false);
  const [copiedOrderNumber, setCopiedOrderNumber] = useState<boolean>(false);

  // Status Update Dialog state
  const [selectedOrderForUpdate, setSelectedOrderForUpdate] = useState<Order | null>(null);
  const [successBanner, setSuccessBanner] = useState<string | null>(null);

  const [, startTransition] = useTransition();

  // 350ms debounce for live fast search
  useEffect(() => {
    const handler = setTimeout(() => {
      startTransition(() => {
        setDebouncedSearch(searchInput.trim());
        setPage(0);
      });
    }, 350);
    return () => clearTimeout(handler);
  }, [searchInput]);

  // Fetch orders from backend
  const fetchOrders = useCallback(async (isSilent = false) => {
    try {
      if (!isSilent) setIsLoading(true);
      setError(null);

      const [ordersRes, statsRes] = await Promise.all([
        adminOrdersService.getOrders({
          page,
          limit: 12,
          status: statusFilter || undefined,
          search: debouncedSearch || undefined,
        }),
        adminOrdersService.getOrderStatusStatistics().catch(() => null),
      ]);

      setData(ordersRes);
      if (statsRes) setStatistics(statsRes);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'فشل في تحميل قائمة الطلبات';
      setError(msg);
    } finally {
      setIsLoading(false);
      setIsRefreshing(false);
    }
  }, [page, statusFilter, debouncedSearch]);

  useEffect(() => {
    fetchOrders();
  }, [fetchOrders]);

  const handleManualRefresh = () => {
    setIsRefreshing(true);
    fetchOrders(true);
  };

  const handleStatusChangeSuccess = (updatedOrder: Order) => {
    setSuccessBanner(
      `تم تحديث حالة الطلب ${updatedOrder.orderNumber} بنجاح إلى "${updatedOrder.statusDisplayAr || updatedOrder.orderStatus}"`
    );
    setTimeout(() => setSuccessBanner(null), 5000);

    // Update locally in orders table
    setData((prev) => {
      if (!prev) return prev;
      return {
        ...prev,
        orders: prev.orders.map((ord) =>
          ord.orderNumber === updatedOrder.orderNumber ? updatedOrder : ord
        ),
      };
    });

    // Update currently open detail drawer if matching
    if (selectedOrder?.orderNumber === updatedOrder.orderNumber) {
      setSelectedOrder(updatedOrder);
    }

    // Refresh status statistics in background
    adminOrdersService.getOrderStatusStatistics().then((stats) => {
      if (stats) setStatistics(stats);
    }).catch(() => {});
  };

  const handleCopyOrderNumber = (orderNumber: string) => {
    navigator.clipboard.writeText(orderNumber);
    setCopiedOrderNumber(true);
    setTimeout(() => setCopiedOrderNumber(false), 2000);
  };

  const formatCurrency = (val: number | undefined | null) => {
    const num = Number(val ?? 0);
    return `${new Intl.NumberFormat('ar-EG-u-nu-latn', { maximumFractionDigits: 0 }).format(num)} ج.م`;
  };

  const formatDate = (dateStr?: string) => {
    if (!dateStr) return '—';
    try {
      return new Date(dateStr).toLocaleDateString('ar-EG-u-nu-latn', {
        year: 'numeric',
        month: 'short',
        day: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      });
    } catch {
      return dateStr;
    }
  };

  return (
    <div className="space-y-6" dir="rtl">
      {/* Top Header & Fast Actions */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 pb-4 border-b border-white/10">
        <div>
          <div className="flex items-center gap-3">
            <h1 className="text-2xl sm:text-3xl font-black text-white tracking-wide">
              إدارة طلبات المتجر
            </h1>
            {data && (
              <span className="px-2.5 py-0.5 text-xs font-bold rounded-full bg-[#C5A880]/15 text-[#C5A880] border border-[#C5A880]/30 font-mono">
                {statistics?.allOrders ?? data.totalElements} طلب إجمالي
              </span>
            )}
          </div>
          <p className="text-sm text-[#9CA3AF] mt-1">
            متابعة وإدارة دورة حياة الطلبات وتحديث حالات الشحن والتوصيل بسلاسة وفورية.
          </p>
        </div>

        <div className="flex items-center gap-2 self-start sm:self-auto">
          <Button
            variant="outline"
            size="sm"
            onClick={handleManualRefresh}
            disabled={isLoading || isRefreshing}
            className="border-white/10 bg-[#161920] text-zinc-300 hover:text-white hover:bg-white/5 gap-2 text-xs"
          >
            <RefreshCw
              className={`w-3.5 h-3.5 ${isRefreshing ? 'animate-spin text-[#C5A880]' : ''}`}
              aria-hidden="true"
            />
            <span>تحديث القائمة</span>
          </Button>
        </div>
      </div>

      {/* Success Notification Banner */}
      {successBanner && (
        <div
          role="status"
          className="p-3.5 rounded-xl bg-emerald-500/10 border border-emerald-500/30 text-emerald-300 text-sm font-semibold flex items-center justify-between animate-in fade-in"
        >
          <div className="flex items-center gap-2">
            <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0" />
            <span>{successBanner}</span>
          </div>
          <button
            type="button"
            onClick={() => setSuccessBanner(null)}
            className="text-xs text-zinc-400 hover:text-white p-1"
            aria-label="إغلاق الإشعار"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
      )}

      {/* Fast 1-Click Status Filter Tabs */}
      <div className="overflow-x-auto pb-2 scrollbar-none">
        <div className="flex items-center gap-2 min-w-max">
          {STATUS_TABS.map((tab) => {
            const isActive = statusFilter === tab.id;
            const Icon = tab.icon;
            const rawCount = tab.countKey && statistics ? statistics[tab.countKey] : null;
            const count = typeof rawCount === 'number' ? rawCount : null;

            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => {
                  setStatusFilter(tab.id);
                  setPage(0);
                }}
                className={`inline-flex items-center gap-2 px-3.5 py-2 rounded-xl text-xs font-bold transition-all cursor-pointer border ${
                  isActive
                    ? 'bg-[#C5A880] text-[#090A0C] border-[#C5A880] shadow-sm font-black'
                    : 'bg-[#111317] text-zinc-400 border-white/10 hover:text-white hover:bg-white/5 hover:border-white/20'
                }`}
              >
                <Icon className={`w-3.5 h-3.5 ${isActive ? 'text-[#090A0C]' : 'text-zinc-500'}`} />
                <span>{tab.label}</span>
                {count !== null && (
                  <span
                    className={`px-1.5 py-0.5 text-[10px] rounded-full font-mono ${
                      isActive
                        ? 'bg-[#090A0C]/20 text-[#090A0C]'
                        : 'bg-white/10 text-zinc-300'
                    }`}
                  >
                    {count}
                  </span>
                )}
              </button>
            );
          })}
        </div>
      </div>

      {/* Search & Utility Bar */}
      <div className="flex flex-col sm:flex-row items-center justify-between gap-3 p-3 rounded-xl border border-white/10 bg-[#111317]">
        <div className="relative w-full sm:w-96">
          <Input
            type="text"
            placeholder="ابحث برقم الطلب (VAR-...)، هاتف العميل، أو الاسم..."
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
            className="w-full pl-9 pr-9 bg-[#161920] border-white/10 text-white placeholder:text-zinc-500 focus:border-[#C5A880] text-xs h-9.5"
          />
          <Search
            className="w-4 h-4 text-zinc-500 absolute right-3 top-1/2 -translate-y-1/2 pointer-events-none"
            aria-hidden="true"
          />
          {searchInput && (
            <button
              type="button"
              onClick={() => setSearchInput('')}
              className="absolute left-3 top-1/2 -translate-y-1/2 text-zinc-500 hover:text-white"
              aria-label="مسح البحث"
            >
              <X className="w-3.5 h-3.5" />
            </button>
          )}
        </div>

        {/* Sort / Results Info */}
        <div className="flex items-center gap-3 w-full sm:w-auto justify-between sm:justify-end text-xs text-zinc-400">
          <span>
            {data ? `عرض ${data.orders.length} من إجمالي ${data.totalElements} طلب` : ''}
          </span>
          <button
            type="button"
            onClick={() => setSortDirection((d) => (d === 'DESC' ? 'ASC' : 'DESC'))}
            aria-label={`ترتيب حسب التاريخ: ${sortDirection === 'DESC' ? 'الأحدث أولاً' : 'الأقدم أولاً'}`}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-white/10 bg-[#161920] text-zinc-300 hover:text-white transition-colors"
          >
            <ArrowUpDown className="w-3.5 h-3.5 text-[#C5A880]" />
            <span>{sortDirection === 'DESC' ? 'الأحدث أولاً' : 'الأقدم أولاً'}</span>
          </button>
        </div>
      </div>

      {/* Error State */}
      {error && (
        <div
          role="alert"
          className="p-4 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-300 text-sm flex items-center justify-between"
        >
          <div className="flex items-center gap-2.5">
            <AlertCircle className="w-5 h-5 shrink-0" aria-hidden="true" />
            <span>{error}</span>
          </div>
          <Button
            size="sm"
            variant="outline"
            onClick={() => fetchOrders()}
            className="border-rose-500/40 text-rose-300 hover:text-white"
          >
            إعادة المحاولة
          </Button>
        </div>
      )}

      {/* Fast Orders Table Container */}
      <div className="rounded-xl border border-white/10 bg-[#111317] overflow-hidden shadow-sm">
        <div className="overflow-x-auto">
          <table className="w-full text-right text-sm">
            <thead className="bg-[#161920] border-b border-white/10 text-xs font-bold text-zinc-400">
              <tr>
                <th scope="col" className="py-3.5 px-4">رقم الطلب</th>
                <th scope="col" className="py-3.5 px-4">بيانات العميل</th>
                <th scope="col" className="py-3.5 px-4">العنوان والمحافظة</th>
                <th scope="col" className="py-3.5 px-4">التاريخ</th>
                <th scope="col" className="py-3.5 px-4">الإجمالي</th>
                <th scope="col" className="py-3.5 px-4 text-center">الحالة الحالية</th>
                <th scope="col" className="py-3.5 px-4 text-center">الإجراءات</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/5 text-zinc-200">
              {isLoading ? (
                Array.from({ length: 6 }).map((_, idx) => (
                  <tr key={`skeleton-${idx}`}>
                    <td className="py-4 px-4">
                      <Skeleton className="h-5 w-28 bg-[#161920]" />
                    </td>
                    <td className="py-4 px-4 space-y-1.5">
                      <Skeleton className="h-4 w-32 bg-[#161920]" />
                      <Skeleton className="h-3 w-24 bg-[#161920]" />
                    </td>
                    <td className="py-4 px-4">
                      <Skeleton className="h-4 w-28 bg-[#161920]" />
                    </td>
                    <td className="py-4 px-4">
                      <Skeleton className="h-4 w-20 bg-[#161920]" />
                    </td>
                    <td className="py-4 px-4">
                      <Skeleton className="h-5 w-24 bg-[#161920]" />
                    </td>
                    <td className="py-4 px-4 text-center">
                      <Skeleton className="h-6 w-24 rounded-full mx-auto bg-[#161920]" />
                    </td>
                    <td className="py-4 px-4 text-center">
                      <Skeleton className="h-8 w-24 mx-auto rounded-lg bg-[#161920]" />
                    </td>
                  </tr>
                ))
              ) : data?.orders.length === 0 ? (
                <tr>
                  <td colSpan={7} className="py-14 text-center text-zinc-400">
                    <PackageCheck
                      className="w-12 h-12 mx-auto text-zinc-600 mb-3"
                      aria-hidden="true"
                    />
                    <p className="font-bold text-base text-white">
                      لا توجد طلبات مطابقة
                    </p>
                    <p className="text-xs text-zinc-500 mt-1">
                      جرب تغيير معايير البحث أو اختيار حالة أخرى من الشريط العلوي.
                    </p>
                  </td>
                </tr>
              ) : (
                data?.orders.map((order) => {
                  const statusMeta = ORDER_STATUS_META[order.orderStatus];
                  return (
                    <tr
                      key={order.orderId}
                      onClick={() => {
                        setSelectedOrder(order);
                        setIsDrawerOpen(true);
                      }}
                      className="hover:bg-white/[0.025] transition-colors cursor-pointer group"
                    >
                      {/* Order Number */}
                      <td className="py-4 px-4">
                        <div className="flex items-center gap-2">
                          <span className="font-mono font-black text-white text-xs group-hover:text-[#C5A880] transition-colors" dir="ltr">
                            {order.orderNumber}
                          </span>
                        </div>
                      </td>

                      {/* Customer */}
                      <td className="py-4 px-4 min-w-[160px]">
                        <div className="font-bold text-white text-sm flex items-center gap-1.5">
                          <User className="w-3.5 h-3.5 text-zinc-500 shrink-0" aria-hidden="true" />
                          <span className="truncate">{order.customerName}</span>
                        </div>
                        <div className="font-mono text-xs text-zinc-400 flex items-center gap-1.5 mt-0.5" dir="ltr">
                          <Phone className="w-3 h-3 text-zinc-500 shrink-0" aria-hidden="true" />
                          <span>{order.customerPhone}</span>
                        </div>
                      </td>

                      {/* Shipping Location */}
                      <td className="py-4 px-4 text-xs text-zinc-300 min-w-[130px]">
                        <div className="flex items-center gap-1.5">
                          <MapPin className="w-3.5 h-3.5 text-zinc-500 shrink-0" />
                          <span className="truncate">
                            {order.shippingGovernorate}
                            {order.shippingCityArea ? ` - ${order.shippingCityArea}` : ''}
                          </span>
                        </div>
                      </td>

                      {/* Date */}
                      <td className="py-4 px-4 text-xs text-zinc-400 whitespace-nowrap font-mono">
                        <div className="flex items-center gap-1.5">
                          <Calendar className="w-3.5 h-3.5 text-zinc-500 shrink-0" aria-hidden="true" />
                          <span>{formatDate(order.createdAt)}</span>
                        </div>
                      </td>

                      {/* Total Amount */}
                      <td className="py-4 px-4 font-mono font-black text-[#C5A880] text-sm whitespace-nowrap">
                        {formatCurrency(order.totalAmount)}
                      </td>

                      {/* Status Badge with glowing dot */}
                      <td className="py-4 px-4 text-center whitespace-nowrap">
                        <Badge
                          variant={statusMeta?.variant || 'secondary'}
                          className="font-bold text-xs"
                        >
                          {statusMeta?.ar || order.statusDisplayAr || order.orderStatus}
                        </Badge>
                      </td>

                      {/* Actions */}
                      <td
                        className="py-4 px-4 text-center whitespace-nowrap"
                        onClick={(e) => e.stopPropagation()} // Prevent row click when pressing buttons
                      >
                        <div className="flex items-center justify-center gap-2">
                          {/* Quick Inspect Drawer Button */}
                          <button
                            type="button"
                            onClick={() => {
                              setSelectedOrder(order);
                              setIsDrawerOpen(true);
                            }}
                            className="p-1.5 rounded-lg border border-white/10 bg-[#161920] text-zinc-300 hover:text-white hover:border-white/20 transition-colors"
                            aria-label={`معاينة تفاصيل الطلب ${order.orderNumber}`}
                            title="معاينة تفاصيل الطلب"
                          >
                            <Eye className="w-4 h-4" />
                          </button>

                          {/* Status Update Modal Button */}
                          <Button
                            size="sm"
                            variant="outline"
                            onClick={() => setSelectedOrderForUpdate(order)}
                            className="font-bold text-xs h-8 px-3 border-white/10 bg-[#161920] text-zinc-200 hover:text-white hover:border-[#C5A880]"
                          >
                            تحديث الحالة
                          </Button>
                        </div>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>

        {/* Fast Pagination Controls Footer */}
        {data && data.totalPages > 1 && (
          <div className="flex flex-col sm:flex-row items-center justify-between gap-3 px-4 py-3.5 border-t border-white/10 bg-[#161920]/60 text-xs text-zinc-400">
            <div>
              عرض صفحة <span className="font-bold text-white">{data.currentPage + 1}</span> من{' '}
              <span className="font-bold text-white">{data.totalPages}</span> (إجمالي{' '}
              {data.totalElements} طلب)
            </div>

            <div className="flex items-center gap-2">
              <Button
                size="sm"
                variant="outline"
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                disabled={data.currentPage === 0 || isLoading}
                className="h-8 px-3 border-white/10 bg-[#111317] text-zinc-300 hover:text-white"
              >
                <ChevronRight className="w-4 h-4 ml-1" aria-hidden="true" />
                <span>السابق</span>
              </Button>
              <Button
                size="sm"
                variant="outline"
                onClick={() => setPage((p) => Math.min(data.totalPages - 1, p + 1))}
                disabled={data.currentPage >= data.totalPages - 1 || isLoading}
                className="h-8 px-3 border-white/10 bg-[#111317] text-zinc-300 hover:text-white"
              >
                <span>التالي</span>
                <ChevronLeft className="w-4 h-4 mr-1" aria-hidden="true" />
              </Button>
            </div>
          </div>
        )}
      </div>

      {/* Slide-over Quick Order Details Sheet Drawer */}
      <Sheet
        isOpen={isDrawerOpen}
        onClose={() => setIsDrawerOpen(false)}
        side="left"
        title="تفاصيل الطلب الفورية"
        className="bg-[#111317] border-r border-white/10 text-white max-w-md w-full"
      >
        {selectedOrder && (
          <div className="space-y-6 text-sm text-zinc-300" dir="rtl">
            {/* Order Identity & Copy Header */}
            <div className="p-4 rounded-xl border border-white/10 bg-[#161920] space-y-3">
              <div className="flex items-center justify-between">
                <div>
                  <span className="text-[11px] text-zinc-500 font-semibold block">رقم الطلب</span>
                  <div className="flex items-center gap-2 mt-0.5">
                    <span className="font-mono font-black text-white text-base" dir="ltr">
                      {selectedOrder.orderNumber}
                    </span>
                    <button
                      type="button"
                      onClick={() => handleCopyOrderNumber(selectedOrder.orderNumber)}
                      className="p-1 rounded text-zinc-400 hover:text-white transition-colors"
                      title="نسخ رقم الطلب"
                      aria-label="نسخ رقم الطلب"
                    >
                      {copiedOrderNumber ? (
                        <Check className="w-3.5 h-3.5 text-emerald-400" />
                      ) : (
                        <Copy className="w-3.5 h-3.5" />
                      )}
                    </button>
                  </div>
                </div>

                <Badge
                  variant={ORDER_STATUS_META[selectedOrder.orderStatus]?.variant || 'secondary'}
                  className="font-bold text-xs"
                >
                  {ORDER_STATUS_META[selectedOrder.orderStatus]?.ar ||
                    selectedOrder.statusDisplayAr ||
                    selectedOrder.orderStatus}
                </Badge>
              </div>

              <div className="pt-2 border-t border-white/5 flex items-center justify-between text-xs text-zinc-400 font-mono">
                <span>تاريخ الإنشاء:</span>
                <span>{formatDate(selectedOrder.createdAt)}</span>
              </div>
            </div>

            {/* Customer & Delivery Information */}
            <div className="space-y-2">
              <h4 className="text-xs font-bold text-zinc-400 tracking-wider">بيانات العميل والشحن</h4>
              <div className="p-3.5 rounded-xl border border-white/10 bg-[#161920] space-y-3 text-xs">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2 font-bold text-white text-sm">
                    <User className="w-4 h-4 text-[#C5A880]" />
                    <span>{selectedOrder.customerName}</span>
                  </div>
                  <a
                    href={`tel:${selectedOrder.customerPhone}`}
                    className="flex items-center gap-1.5 px-2.5 py-1 rounded-md bg-emerald-500/10 text-emerald-400 border border-emerald-500/20 font-mono font-bold hover:bg-emerald-500/20 transition-colors"
                    dir="ltr"
                  >
                    <Phone className="w-3 h-3" />
                    <span>{selectedOrder.customerPhone}</span>
                  </a>
                </div>

                <div className="pt-2 border-t border-white/5 space-y-1">
                  <div className="flex items-center gap-1.5 text-zinc-300 font-medium">
                    <MapPin className="w-3.5 h-3.5 text-[#C5A880] shrink-0" />
                    <span>
                      {selectedOrder.shippingGovernorate}
                      {selectedOrder.shippingCityArea ? ` - ${selectedOrder.shippingCityArea}` : ''}
                    </span>
                  </div>
                  <p className="text-zinc-400 pr-5">
                    {selectedOrder.shippingDetailedAddress || 'لا توجد تفاصيل إضافية'}
                  </p>
                </div>

                {selectedOrder.customerNotes && (
                  <div className="p-2.5 rounded-lg bg-amber-500/10 border border-amber-500/20 text-amber-300 text-xs">
                    <span className="font-bold block mb-0.5">ملاحظات العميل:</span>
                    <span>{selectedOrder.customerNotes}</span>
                  </div>
                )}
              </div>
            </div>

            {/* Order Items Breakdown */}
            <div className="space-y-2">
              <h4 className="text-xs font-bold text-zinc-400 tracking-wider">
                محتويات الطلب ({selectedOrder.items?.length || 0} منتجات)
              </h4>
              <div className="space-y-2 max-h-60 overflow-y-auto pr-1">
                {selectedOrder.items && selectedOrder.items.length > 0 ? (
                  selectedOrder.items.map((item) => (
                    <div
                      key={item.orderItemId || item.productId}
                      className="p-3 rounded-lg border border-white/5 bg-[#161920] flex items-center justify-between gap-3 text-xs"
                    >
                      <div className="flex items-center gap-2.5 min-w-0">
                        {item.imageUrl ? (
                          <div className="w-10 h-10 rounded-md overflow-hidden bg-black/40 shrink-0 border border-white/10 relative">
                            <Image
                              src={item.imageUrl}
                              alt={item.productNameAr || 'Product'}
                              fill
                              sizes="40px"
                              unoptimized
                              className="object-cover"
                            />
                          </div>
                        ) : (
                          <div className="w-10 h-10 rounded-md bg-white/5 flex items-center justify-center shrink-0 border border-white/10">
                            <Package className="w-5 h-5 text-zinc-500" />
                          </div>
                        )}
                        <div className="min-w-0">
                          <p className="font-bold text-white truncate">
                            {item.productNameAr || item.productSku}
                          </p>
                          <p className="text-[11px] text-zinc-500 font-mono">
                            SKU: {item.productSku} • الكمية: {item.quantity}
                          </p>
                        </div>
                      </div>

                      <div className="text-left font-mono font-bold text-[#C5A880] shrink-0">
                        {formatCurrency(item.totalPrice)}
                      </div>
                    </div>
                  ))
                ) : (
                  <div className="p-4 rounded-lg bg-[#161920] text-center text-xs text-zinc-500">
                    لا توجد منتجات مسجلة في هذا الطلب
                  </div>
                )}
              </div>
            </div>

            {/* Financial Summary */}
            <div className="p-3.5 rounded-xl border border-white/10 bg-[#161920] space-y-2 text-xs">
              <div className="flex items-center justify-between text-zinc-400">
                <span>المجموع الفرعي:</span>
                <span className="font-mono">{formatCurrency(selectedOrder.subtotal)}</span>
              </div>
              <div className="flex items-center justify-between text-zinc-400">
                <span>مصاريف الشحن:</span>
                <span className="font-mono">{formatCurrency(selectedOrder.shippingFee)}</span>
              </div>
              {selectedOrder.discountTotal > 0 && (
                <div className="flex items-center justify-between text-emerald-400">
                  <span>الخصم:</span>
                  <span className="font-mono">-{formatCurrency(selectedOrder.discountTotal)}</span>
                </div>
              )}
              <div className="pt-2 border-t border-white/10 flex items-center justify-between text-sm font-black text-white">
                <span>الإجمالي النهائي:</span>
                <span className="font-mono text-[#C5A880] text-base">
                  {formatCurrency(selectedOrder.totalAmount)}
                </span>
              </div>
              <div className="pt-1 flex items-center justify-between text-[11px] text-zinc-500">
                <span>طريقة الدفع:</span>
                <span className="font-semibold text-zinc-300">
                  {getAdminPaymentMethodLabel(selectedOrder.paymentMethod)}
                </span>
              </div>
            </div>

            {/* Quick Status Action Bar */}
            <div className="pt-2">
              <Button
                variant="default"
                size="sm"
                onClick={() => {
                  setSelectedOrderForUpdate(selectedOrder);
                }}
                className="w-full bg-[#C5A880] text-[#090A0C] hover:bg-[#D4BC9A] font-black text-xs h-10 shadow-sm"
              >
                تحديث حالة الطلب الآن
              </Button>
            </div>
          </div>
        )}
      </Sheet>

      {/* Order Status Update Dialog */}
      <OrderStatusUpdateDialog
        order={selectedOrderForUpdate}
        isOpen={!!selectedOrderForUpdate}
        onClose={() => setSelectedOrderForUpdate(null)}
        onSuccess={handleStatusChangeSuccess}
      />
    </div>
  );
}
