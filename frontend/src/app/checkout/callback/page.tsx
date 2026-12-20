'use client';

import React, { useEffect, useState, Suspense } from 'react';
import { useRouter, useSearchParams } from 'next/navigation';
import Link from 'next/link';
import { useCart } from '@/context/CartContext';
import { useAuth } from '@/context/AuthContext';
import { ordersService } from '@/services/orders';
import { ApiError } from '@/services/api';
import { isValidEgyptianMobile, normalizeEgyptianPhone } from '@/lib/utils/phone';
import { Order } from '@/types';
import { Button } from '@/components/ui/Button';
import { Input } from '@/components/ui/Input';
import { Card, CardHeader, CardTitle, CardContent } from '@/components/ui/Card';
import { CheckCircle2, AlertCircle, Loader2, RotateCcw, Banknote, ShieldCheck, Phone } from 'lucide-react';

const INVALID_EGYPTIAN_PHONE_ERROR = 'يرجى إدخال رقم هاتف مصري صحيح مكون من 11 رقماً';
const PHONE_INPUT_ID = 'cod-verification-phone';
const PHONE_ERROR_ID = `${PHONE_INPUT_ID}-error`;
const PHONE_HELPER_ID = 'cod-phone-session-helper';

function toAsciiDigits(raw: string): string {
  return raw
    .replace(/[\u0660-\u0669]/g, (digit) => String(digit.charCodeAt(0) - 0x0660))
    .replace(/[\u06F0-\u06F9]/g, (digit) => String(digit.charCodeAt(0) - 0x06f0));
}

function normalizePhoneInput(raw: string): string {
  return normalizeEgyptianPhone(toAsciiDigits(raw));
}

function extractErrorMessage(err: unknown): string {
  if (err instanceof ApiError || err instanceof Error) {
    return err.message;
  }
  if (typeof err === 'object' && err !== null && 'message' in err) {
    const msg = (err as { message?: unknown }).message;
    if (typeof msg === 'string') return msg;
  }
  return '';
}

function isPhoneOrSessionRequiredError(err: unknown): boolean {
  if (err instanceof ApiError && err.status === 401) {
    return true;
  }
  const status =
    typeof err === 'object' && err !== null && 'status' in err
      ? (err as { status?: unknown }).status
      : undefined;
  if (status === 401) {
    return true;
  }

  const message = extractErrorMessage(err);
  const normalized = message.toLowerCase();
  return (
    message.includes('رقم الهاتف') ||
    message.includes('الهاتف المسجل') ||
    message.includes('غير متطابقة') ||
    normalized.includes('phone') ||
    normalized.includes('session expired') ||
    normalized.includes('unauthorized')
  );
}

function PaymentCallbackContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { clearCart } = useCart();
  const { isAuthenticated, isLoading: isAuthLoading } = useAuth();

  const successParam = searchParams.get('success');
  const urlOrderNumber =
    searchParams.get('orderNumber')?.trim() ||
    searchParams.get('order_number')?.trim() ||
    searchParams.get('merchant_order_id')?.trim() ||
    '';
  const transactionId =
    searchParams.get('transactionId')?.trim() ||
    searchParams.get('txn_response_code')?.trim() ||
    null;
  const errorMessage =
    searchParams.get('errorMessage')?.trim() ||
    'تعذر خصم المبلغ من البنك أو تم إلغاء العملية.';

  const isSuccess = successParam === 'true';

  const [cachedOrder, setCachedOrder] = useState<Order | null>(null);
  const [hasCheckedStorage, setHasCheckedStorage] = useState(false);
  const [phoneInput, setPhoneInput] = useState('');
  const [phoneError, setPhoneError] = useState<string | null>(null);
  const [forcePhoneFallback, setForcePhoneFallback] = useState(false);
  const [isConvertingToCod, setIsConvertingToCod] = useState(false);
  const [conversionError, setConversionError] = useState<string | null>(null);

  useEffect(() => {
    const cached = ordersService.getLastPlacedOrder(urlOrderNumber || undefined);
    setCachedOrder(cached);
    setHasCheckedStorage(true);
  }, [urlOrderNumber]);

  useEffect(() => {
    if (!isSuccess || !hasCheckedStorage) {
      return;
    }

    const targetOrderNumber = urlOrderNumber || cachedOrder?.orderNumber || 'VAR-ORD-PENDING';

    // 1. Update last placed order to CONFIRMED
    if (cachedOrder) {
      const confirmedOrder: Order = {
        ...cachedOrder,
        orderStatus: 'CONFIRMED',
      };
      if (typeof window !== 'undefined') {
        try {
          sessionStorage.setItem('varellion_last_order', JSON.stringify(confirmedOrder));
          sessionStorage.setItem(
            `varellion_last_order_${confirmedOrder.orderNumber || targetOrderNumber}`,
            JSON.stringify(confirmedOrder)
          );
        } catch (storageErr) {
          console.warn('[PaymentCallback] Failed to update cached order in sessionStorage:', storageErr);
        }
      }
    }

    // 2. Clear cart
    clearCart();

    // 3. Smooth transition to order success page
    const timer = setTimeout(() => {
      router.push(`/checkout/success?orderNumber=${encodeURIComponent(targetOrderNumber)}`);
    }, 1500);

    return () => clearTimeout(timer);
  }, [isSuccess, hasCheckedStorage, urlOrderNumber, cachedOrder, clearCart, router]);

  const orderNumber = urlOrderNumber || cachedOrder?.orderNumber || 'VAR-ORD-PENDING';
  const cachedPhone = cachedOrder?.customerPhone?.trim() || '';
  const normalizedCachedPhone = cachedPhone ? normalizePhoneInput(cachedPhone) : '';
  const hasValidCachedPhone =
    Boolean(normalizedCachedPhone) && isValidEgyptianMobile(normalizedCachedPhone);
  const isAuthChecking = Boolean(isAuthLoading);

  const needsPhoneUpfront =
    hasCheckedStorage && !isAuthChecking && !isAuthenticated && !hasValidCachedPhone;
  const showPhoneInput = needsPhoneUpfront || forcePhoneFallback;

  // Convert to COD fallback handler if payment failed
  const handleConvertToCod = async (event?: React.FormEvent<HTMLFormElement>) => {
    if (event) {
      event.preventDefault();
    }
    if (isConvertingToCod) {
      return;
    }

    setConversionError(null);

    const latestCached = hasCheckedStorage
      ? cachedOrder
      : ordersService.getLastPlacedOrder(urlOrderNumber || undefined);
    const effectiveOrderNumber = urlOrderNumber || latestCached?.orderNumber || 'VAR-ORD-PENDING';
    const rawCachedPhone = latestCached?.customerPhone?.trim() || '';
    const cleanCachedPhone = rawCachedPhone ? normalizePhoneInput(rawCachedPhone) : '';
    const validCachedPhone =
      cleanCachedPhone && isValidEgyptianMobile(cleanCachedPhone) ? cleanCachedPhone : '';

    const requiresUserPhoneInput = showPhoneInput || (!isAuthenticated && !validCachedPhone);
    let phoneToSubmit: string | undefined;

    if (requiresUserPhoneInput) {
      if (!showPhoneInput) {
        setForcePhoneFallback(true);
      }

      const normalizedEntered = normalizePhoneInput(phoneInput);
      if (!isValidEgyptianMobile(normalizedEntered)) {
        setPhoneError(INVALID_EGYPTIAN_PHONE_ERROR);
        return;
      }

      setPhoneError(null);
      phoneToSubmit = normalizedEntered;
    } else if (validCachedPhone) {
      phoneToSubmit = validCachedPhone;
    }

    setIsConvertingToCod(true);
    try {
      const updated = await ordersService.convertToCod({
        orderNumber: effectiveOrderNumber,
        phone: phoneToSubmit,
      });

      clearCart();
      router.push(
        `/checkout/success?orderNumber=${encodeURIComponent(updated.orderNumber || effectiveOrderNumber)}&converted_to_cod=true`
      );
    } catch (err: unknown) {
      console.error('[PaymentCallback] Authoritative COD conversion failed:', err);
      setIsConvertingToCod(false);

      const rawMessage = extractErrorMessage(err);
      const needsPhoneRecovery = isPhoneOrSessionRequiredError(err);

      if (needsPhoneRecovery) {
        setForcePhoneFallback(true);
        setPhoneError(null);
      }

      const hasArabic = /[\u0600-\u06FF]/.test(rawMessage);
      if (hasArabic) {
        setConversionError(rawMessage);
      } else if (needsPhoneRecovery) {
        setConversionError(
          'انتهت جلسة التحقق أو يلزم تأكيد ملكية الطلب. يرجى إدخال رقم الهاتف المسجل مع الطلب للمتابعة.'
        );
      } else {
        setConversionError(
          rawMessage && !rawMessage.startsWith('API request failed')
            ? rawMessage
            : 'تعذر تأكيد تحويل الطلب للدفع عند الاستلام عبر الخادم. يرجى إعادة المحاولة أو التواصل مع خدمة العملاء.'
        );
      }
    }
  };

  if (isSuccess) {
    return (
      <div className="min-h-[70vh] flex items-center justify-center py-16 px-4">
        <div className="max-w-md w-full text-center space-y-5">
          <div className="mx-auto w-20 h-20 rounded-full bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 flex items-center justify-center ring-8 ring-emerald-500/5 animate-pulse">
            <CheckCircle2 className="w-10 h-10" aria-hidden="true" />
          </div>

          <div className="space-y-1.5">
            <span className="text-xs font-bold tracking-widest text-emerald-600 dark:text-emerald-400 uppercase">
              تم التحقق البنكي بنجاح
            </span>
            <h1 className="text-2xl font-black text-foreground">
              تم تأكيد وسداد طلبك بنجاح!
            </h1>
            <p className="text-xs text-muted-foreground">
              رقم العملية: <span className="font-mono font-bold text-foreground">{transactionId || 'APPROVED'}</span>
            </p>
          </div>

          <div className="flex items-center justify-center gap-2 text-xs text-muted-foreground pt-4">
            <Loader2 className="h-4 w-4 animate-spin text-primary" aria-hidden="true" />
            <span>جاري نقلك إلى إشعار الفاتورة الرسمية…</span>
          </div>
        </div>
      </div>
    );
  }

  // Payment Failed or Cancelled View
  return (
    <div className="min-h-[70vh] flex items-center justify-center py-16 px-4">
      <Card className="max-w-lg w-full border border-destructive/20 bg-card shadow-lg text-start overflow-hidden">
        <CardHeader className="bg-destructive/10 border-b border-destructive/20 pb-4">
          <div className="flex items-center gap-3">
            <div className="p-2.5 rounded-full bg-destructive/20 text-destructive shrink-0">
              <AlertCircle className="h-6 w-6" aria-hidden="true" />
            </div>
            <div>
              <CardTitle as="h2" className="text-base font-black text-foreground">
                تعذر إتمام الدفع الإلكتروني عبر البنك
              </CardTitle>
              <p className="text-xs text-muted-foreground mt-0.5">
                رقم الطلب المعلق: <span className="font-mono font-bold text-foreground">{orderNumber}</span>
              </p>
            </div>
          </div>
        </CardHeader>

        <CardContent className="space-y-5 pt-5 text-xs">
          <div className="p-3.5 rounded-xl bg-muted/50 border border-border/60 text-muted-foreground leading-relaxed">
            {errorMessage}
          </div>

          {conversionError && (
            <div
              role="alert"
              className="p-3.5 rounded-xl bg-destructive/10 border border-destructive/30 text-destructive text-xs font-semibold leading-relaxed flex items-start gap-2"
            >
              <AlertCircle className="h-4 w-4 shrink-0 mt-0.5" aria-hidden="true" />
              <span>{conversionError}</span>
            </div>
          )}

          <div className="space-y-3">
            <h3 className="font-bold text-foreground">اختر كيف تفضل المتابعة دون فقدان طلبك:</h3>

            <form onSubmit={handleConvertToCod} noValidate className="space-y-3">
              {showPhoneInput && (
                <div className="p-3.5 rounded-xl bg-amber-500/10 border border-amber-500/30 space-y-3">
                  <div className="flex items-start gap-2 text-amber-800 dark:text-amber-300">
                    <Phone className="h-4 w-4 shrink-0 mt-0.5" aria-hidden="true" />
                    <div className="space-y-1">
                      <p className="font-bold text-xs text-foreground">
                        تأكيد رقم الهاتف لإتمام التحويل
                      </p>
                      <p id={PHONE_HELPER_ID} className="text-[11px] leading-relaxed text-muted-foreground">
                        نظراً لإعادة تعيين جلسة المتصفح أثناء العودة من بوابة الدفع، يرجى إدخال رقم الموبايل المصري المسجل عند إنشاء الطلب لتأكيد تحويله إلى الدفع عند الاستلام بأمان.
                      </p>
                    </div>
                  </div>

                  <Input
                    id={PHONE_INPUT_ID}
                    type="tel"
                    inputMode="tel"
                    autoComplete="tel"
                    dir="ltr"
                    label="رقم الهاتف المسجل بالطلب"
                    placeholder="01XXXXXXXXX"
                    value={phoneInput}
                    onChange={(event) => {
                      setPhoneInput(event.target.value);
                      if (phoneError) setPhoneError(null);
                      if (conversionError) setConversionError(null);
                    }}
                    error={phoneError ?? undefined}
                    disabled={isConvertingToCod}
                    aria-describedby={
                      phoneError ? `${PHONE_ERROR_ID} ${PHONE_HELPER_ID}` : PHONE_HELPER_ID
                    }
                    className="text-left font-mono bg-background"
                  />
                </div>
              )}

              {/* Option A: Convert to Cash on Delivery (Hero action) */}
              <Button
                type="submit"
                variant="luxury"
                size="lg"
                disabled={isConvertingToCod}
                aria-busy={isConvertingToCod}
                className="w-full gap-2 font-bold cursor-pointer min-h-[48px]"
              >
                {isConvertingToCod ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                    <span>جاري تحويل الطلب للدفع كاش…</span>
                  </>
                ) : (
                  <>
                    <Banknote className="h-4 w-4" aria-hidden="true" />
                    <span>تأكيد الطلب الآن كـ (الدفع عند الاستلام)</span>
                  </>
                )}
              </Button>
            </form>

            {/* Option B: Retry Online Payment */}
            <Link
              href="/checkout"
              tabIndex={isConvertingToCod ? -1 : undefined}
              aria-disabled={isConvertingToCod || undefined}
              className={
                isConvertingToCod ? 'block w-full pointer-events-none opacity-60' : 'block w-full'
              }
            >
              <Button
                type="button"
                variant="outline"
                size="default"
                disabled={isConvertingToCod}
                className="w-full gap-2 text-xs font-semibold cursor-pointer min-h-[44px]"
              >
                <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                <span>إعادة محاولة الدفع ببطاقة أخرى</span>
              </Button>
            </Link>
          </div>

          <div className="pt-2 border-t border-border/50 flex items-center justify-between text-[11px] text-muted-foreground">
            <span className="flex items-center gap-1">
              <ShieldCheck className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
              منتجاتك محفوظة في السلة بأمان
            </span>
            <Link href="/products" className="text-primary hover:underline font-semibold">
              الرجوع للتسوق
            </Link>
          </div>
        </CardContent>
      </Card>
    </div>
  );
}

export default function PaymentCallbackPage() {
  return (
    <div className="min-h-screen bg-background">
      <Suspense
        fallback={
          <div className="min-h-[50vh] flex items-center justify-center text-xs text-muted-foreground">
            جاري تأكيد حالة المعاملة البنكية…
          </div>
        }
      >
        <PaymentCallbackContent />
      </Suspense>
    </div>
  );
}
