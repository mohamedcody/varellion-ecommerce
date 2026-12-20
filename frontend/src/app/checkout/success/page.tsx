'use client';

import React, { useEffect, useState, Suspense } from 'react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { ordersService } from '@/services/orders';
import { getAccessToken } from '@/services/api';
import { useAuth } from '@/context/AuthContext';
import { siteConfig } from '@/config/site';
import { Order, PaymentMethod } from '@/types';
import { Button } from '@/components/ui/Button';
import { Card, CardHeader, CardTitle, CardContent } from '@/components/ui/Card';
import {
  CheckCircle2,
  Package,
  PhoneCall,
  Clock,
  MapPin,
  ArrowRight,
  ShoppingBag,
  Copy,
  Check,
  ShieldCheck,
  Printer,
  Truck,
  MessageCircle,
} from 'lucide-react';

function getPaymentSuccessDisplay(method?: PaymentMethod): {
  stepTitle: string;
  stepDescription: string;
  methodLabel: string;
  totalLabel: string;
} {
  switch (method) {
    case 'CARD':
      return {
        stepTitle: 'المعاينة والاستلام (مدفوع إلكترونياً)',
        stepDescription:
          'عند وصول المندوب، استلم شحنتك فوراً دون دفع أي مبالغ إضافية، مع كامل حقك في فحص ومعاينة المنتج.',
        methodLabel: 'بطاقة بنكية / محفظة إلكترونية (Paymob)',
        totalLabel: 'إجمالي المبلغ المسدد بالكامل:',
      };
    case 'INSTAPAY':
      return {
        stepTitle: 'المعاينة والاستلام (إنستاباي)',
        stepDescription:
          'عند وصول المندوب، يحق لك فتح الشحنة ومعاينتها بالكامل وفقاً لتأكيد التحويل عبر إنستاباي.',
        methodLabel: 'إنستاباي (InstaPay)',
        totalLabel: 'إجمالي قيمة الطلب:',
      };
    case 'VODAFONE_CASH':
      return {
        stepTitle: 'المعاينة والاستلام (فودافون كاش)',
        stepDescription:
          'عند وصول المندوب، يحق لك فتح الشحنة ومعاينتها بالكامل وفقاً لتأكيد التحويل عبر فودافون كاش.',
        methodLabel: 'فودافون كاش',
        totalLabel: 'إجمالي قيمة الطلب:',
      };
    case 'CASH_ON_DELIVERY':
      return {
        stepTitle: 'المعاينة والاستلام والدفع نقداً',
        stepDescription:
          'عند وصول المندوب، يحق لك فتح الشحنة ومعاينتها بالكامل، ثم سداد المبلغ نقداً عند الرضا التام.',
        methodLabel: 'الدفع عند الاستلام (COD)',
        totalLabel: 'المبلغ المطلوب عند الاستلام:',
      };
    case 'UNKNOWN':
      return {
        stepTitle: 'المعاينة والاستلام',
        stepDescription:
          'عند وصول المندوب، يحق لك فتح الشحنة ومعاينتها بالكامل قبل إتمام الاستلام.',
        methodLabel: 'غير محدد (سجل تاريخي)',
        totalLabel: 'إجمالي قيمة الطلب:',
      };
    default:
      return {
        stepTitle: 'المعاينة والاستلام',
        stepDescription:
          'عند وصول المندوب، يحق لك فتح الشحنة ومعاينتها بالكامل قبل إتمام الاستلام.',
        methodLabel: 'غير محدد (سجل تاريخي)',
        totalLabel: 'إجمالي قيمة الطلب:',
      };
  }
}

function OrderSuccessContent() {
  const searchParams = useSearchParams();
  const urlOrderNumber = searchParams.get('orderNumber');
  const { isAuthenticated, isLoading } = useAuth();

  const [order, setOrder] = useState<Order | null>(null);
  const [copied, setCopied] = useState(false);
  const [copiedLink, setCopiedLink] = useState(false);
  const [origin, setOrigin] = useState('');

  useEffect(() => {
    let isMounted = true;
    const cachedOrder = ordersService.getLastPlacedOrder(urlOrderNumber || undefined);
    if (cachedOrder) {
      setOrder(cachedOrder);
    } else if (urlOrderNumber && !isLoading && (isAuthenticated || Boolean(getAccessToken()))) {
      ordersService
        .getMyOrders(0, 10)
        .then((myOrders) => {
          if (isMounted && myOrders.length > 0) {
            const match = myOrders.find((o) => o.orderNumber === urlOrderNumber);
            if (match) {
              setOrder(match);
            }
          }
        })
        .catch(() => {});
    }
    if (typeof window !== 'undefined') {
      setOrigin(window.location.origin);
    }
    return () => {
      isMounted = false;
    };
  }, [urlOrderNumber, isAuthenticated, isLoading]);

  const displayOrderNumber = order?.orderNumber || urlOrderNumber || 'VAR-ORD-PENDING';
  const paymentDisplay = getPaymentSuccessDisplay(order?.paymentMethod);

  const directTrackUrl = origin
    ? `${origin}/track-order?orderNumber=${encodeURIComponent(displayOrderNumber)}${order?.customerPhone ? `&phone=${encodeURIComponent(order.customerPhone)}` : ''}`
    : `/track-order?orderNumber=${encodeURIComponent(displayOrderNumber)}`;

  const handleCopyOrderNumber = () => {
    if (navigator.clipboard) {
      navigator.clipboard.writeText(displayOrderNumber);
      setCopied(true);
      setTimeout(() => setCopied(false), 2500);
    }
  };

  const handleCopyDirectLink = () => {
    if (navigator.clipboard) {
      navigator.clipboard.writeText(directTrackUrl);
      setCopiedLink(true);
      setTimeout(() => setCopiedLink(false), 2500);
    }
  };

  const handlePrint = () => {
    if (typeof window !== 'undefined') {
      window.print();
    }
  };

  // WhatsApp concierge message formatting: prevents empty fields or 0 EGP totals
  const brandWhatsAppBase = siteConfig.whatsappUrl || 'https://wa.me/201000000000';
  const customerWhatsAppMessage = order && order.totalAmount > 0
    ? `👑 *طلب تأكيد ومتابعة شحنة من VARELLION* 👑

مرحباً خدمة عملاء VARELLION، أود تأكيد وتتبع تفاصيل طلبي:
🔖 *رقم الطلب:* ${displayOrderNumber}
👤 *الاسم:* ${order.customerName || ''}
📱 *الهاتف:* ${order.customerPhone || ''}
📍 *المحافظة:* ${order.shippingGovernorate || ''} — ${order.shippingCityArea || ''}
💰 *المبلغ المطلوب:* ${order.totalAmount.toLocaleString('ar-EG')} ج.م

🔗 *رابط التتبع المباشر للشحنة:*
${directTrackUrl}

شكراً لكم ✨`
    : `👑 *استفسار عن طلب من VARELLION* 👑

مرحباً خدمة عملاء VARELLION، أود الاستفسار عن حالة طلبي:
🔖 *رقم الطلب:* ${displayOrderNumber}

🔗 *رابط التتبع المباشر للشحنة:*
${directTrackUrl}

شكراً لكم ✨`;

  const conciergeWhatsAppUrl = `${brandWhatsAppBase}?text=${encodeURIComponent(customerWhatsAppMessage)}`;

  return (
    <div className="container mx-auto px-4 sm:px-6 lg:px-8 max-w-4xl py-10 md:py-16 text-start">
      {/* 1. Celebration Header */}
      <div className="text-center space-y-4 mb-10">
        <div className="mx-auto w-20 h-20 rounded-full bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 flex items-center justify-center ring-8 ring-emerald-500/5">
          <CheckCircle2 className="w-10 h-10" aria-hidden="true" />
        </div>

        <div className="space-y-1.5">
          <span className="text-xs font-bold tracking-widest text-gold-500 uppercase">
            طلبك مؤكد وجارٍ التجهيز
          </span>
          <h1 className="text-2xl md:text-3xl font-bold text-foreground">
            شكراً لثقتك في VARELLION!
          </h1>
          <p className="text-sm text-muted-foreground max-w-md mx-auto">
            تم استلام تفاصيل طلبك بنجاح، وسيتم شحنه مباشرة إلى عنوانك مع ميزة المعاينة قبل الدفع.
          </p>
        </div>

        {/* Order Number Badge & Copy */}
        <div className="inline-flex items-center gap-3 p-2.5 px-4 rounded-xl border border-border bg-card shadow-xs">
          <div className="text-xs text-muted-foreground">
            رقم الطلب: <strong className="text-foreground font-mono text-sm">{displayOrderNumber}</strong>
          </div>
          <button
            type="button"
            onClick={handleCopyOrderNumber}
            className="flex items-center gap-1 text-xs text-primary font-bold hover:underline cursor-pointer"
            aria-label="نسخ رقم الطلب"
          >
            {copied ? (
              <>
                <Check className="h-3.5 w-3.5 text-emerald-600" aria-hidden="true" />
                <span>تم النسخ</span>
              </>
            ) : (
              <>
                <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                <span>نسخ</span>
              </>
            )}
          </button>
        </div>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-12 gap-8 items-start">
        {/* Left Column: What Happens Next & Instructions (7 cols) */}
        <div className="md:col-span-7 space-y-6">
          <Card className="border border-border/80 bg-card shadow-xs">
            <CardHeader className="border-b border-border/40 pb-3">
              <CardTitle as="h2" className="text-sm font-bold flex items-center gap-2">
                <Clock className="h-4 w-4 text-primary" aria-hidden="true" />
                <span>ماذا يحدث بعد ذلك؟ (خطوات التوصيل)</span>
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-4 pt-4 text-xs">
              {/* Step 1 */}
              <div className="flex items-start gap-3">
                <div className="w-6 h-6 rounded-full bg-primary/10 text-primary font-black flex items-center justify-center shrink-0 text-xs">
                  1
                </div>
                <div>
                  <h3 className="font-bold text-foreground">مراجعة وتأكيد هاتفي</h3>
                  <p className="text-muted-foreground mt-0.5 leading-relaxed">
                    سيتواصل معك ممثل خدمة عملاء VARELLION هاتفياً أو عبر واتساب لتأكيد جاهزية العنوان وموعد التسليم.
                  </p>
                </div>
              </div>

              {/* Step 2 */}
              <div className="flex items-start gap-3">
                <div className="w-6 h-6 rounded-full bg-primary/10 text-primary font-black flex items-center justify-center shrink-0 text-xs">
                  2
                </div>
                <div>
                  <h3 className="font-bold text-foreground">التجهيز والتغليف الملكي</h3>
                  <p className="text-muted-foreground mt-0.5 leading-relaxed">
                    يتم فحص القطع يدوياً ووضعها في علب VARELLION الفاخرة مع بطاقات الضمان المعتمدة.
                  </p>
                </div>
              </div>

              {/* Step 3 */}
              <div className="flex items-start gap-3">
                <div className="w-6 h-6 rounded-full bg-primary/10 text-primary font-black flex items-center justify-center shrink-0 text-xs">
                  3
                </div>
                <div>
                  <h3 className="font-bold text-foreground">
                    {paymentDisplay.stepTitle}
                  </h3>
                  <p className="text-muted-foreground mt-0.5 leading-relaxed">
                    {paymentDisplay.stepDescription}
                  </p>
                </div>
              </div>
            </CardContent>
          </Card>

          {/* Delivery & Customer Details Card */}
          {order && (
            <Card className="border border-border/80 bg-card shadow-xs">
              <CardHeader className="border-b border-border/40 pb-3">
                <CardTitle as="h2" className="text-sm font-bold flex items-center gap-2">
                  <MapPin className="h-4 w-4 text-primary" aria-hidden="true" />
                  <span>بيانات الشحن والتوصيل</span>
                </CardTitle>
              </CardHeader>
              <CardContent className="space-y-2.5 pt-4 text-xs">
                <div className="flex justify-between">
                  <span className="text-muted-foreground">اسم المستلم:</span>
                  <span className="font-bold text-foreground">{order.customerName}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-muted-foreground">رقم الهاتف:</span>
                  <span className="font-mono font-bold text-foreground" dir="ltr">
                    {order.customerPhone}
                  </span>
                </div>
                <div className="flex justify-between">
                  <span className="text-muted-foreground">المحافظة والمنطقة:</span>
                  <span className="font-bold text-foreground">
                    {order.shippingGovernorate} — {order.shippingCityArea}
                  </span>
                </div>
                <div className="flex justify-between">
                  <span className="text-muted-foreground">العنوان التفصيلي:</span>
                  <span className="font-medium text-foreground max-w-[60%] text-end">
                    {order.shippingDetailedAddress}
                  </span>
                </div>
                <div className="flex justify-between pt-2 border-t border-border/50">
                  <span className="text-muted-foreground">طريقة السداد:</span>
                  <span className="font-bold text-primary flex items-center gap-1">
                    <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" />
                    {paymentDisplay.methodLabel}
                  </span>
                </div>
              </CardContent>
            </Card>
          )}

          {/* WhatsApp Tracking Concierge Card */}
          <Card className="border border-emerald-500/30 bg-emerald-500/5 shadow-xs">
            <CardHeader className="border-b border-emerald-500/20 pb-3">
              <CardTitle as="h2" className="text-sm font-bold flex items-center justify-between">
                <div className="flex items-center gap-2 text-emerald-800 dark:text-emerald-400">
                  <MessageCircle className="h-4 w-4" aria-hidden="true" />
                  <span>خدمة تتبع الطلب عبر واتساب (WhatsApp Concierge)</span>
                </div>
                <span className="text-[10px] bg-emerald-500/20 text-emerald-800 dark:text-emerald-300 font-bold px-2 py-0.5 rounded-full">
                  تتبع مباشر بنقرة واحدة
                </span>
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-3 pt-3 text-xs">
              <p className="text-muted-foreground leading-relaxed">
                تواصل مباشرة مع خدمة عملاء VARELLION عبر واتساب لتأكيد شحنتك، أو استفسر عن موعد وصول المندوب ومتابعة خط السير برابط التتبع المباشر.
              </p>

              <div className="flex flex-col sm:flex-row gap-2 pt-1">
                <a
                  href={conciergeWhatsAppUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="flex-1"
                >
                  <Button
                    type="button"
                    variant="default"
                    size="default"
                    className="w-full gap-2 text-xs font-bold bg-emerald-700 hover:bg-emerald-800 text-white cursor-pointer min-h-[42px]"
                  >
                    <MessageCircle className="w-4 h-4" aria-hidden="true" />
                    <span>تأكيد ومتابعة الطلب مع خدمة العملاء عبر واتساب</span>
                  </Button>
                </a>

                <Button
                  type="button"
                  variant="outline"
                  size="default"
                  onClick={handleCopyDirectLink}
                  className="gap-2 text-xs font-semibold cursor-pointer border-emerald-600/30 text-emerald-800 dark:text-emerald-400 hover:bg-emerald-500/10 min-h-[42px]"
                >
                  {copiedLink ? (
                    <>
                      <Check className="w-4 h-4 text-emerald-600" aria-hidden="true" />
                      <span>تم نسخ الرابط المباشر</span>
                    </>
                  ) : (
                    <>
                      <Copy className="w-4 h-4" aria-hidden="true" />
                      <span>نسخ رابط التتبع المباشر</span>
                    </>
                  )}
                </Button>
              </div>
            </CardContent>
          </Card>

          {/* Action Buttons */}
          <div className="space-y-3 pt-2">
            <Link
              href={directTrackUrl}
              className="block w-full"
            >
              <Button
                variant="outline"
                size="default"
                className="w-full gap-2 text-xs font-bold border-primary/50 text-primary hover:bg-primary/5 cursor-pointer min-h-[46px]"
              >
                <Truck className="w-4 h-4" aria-hidden="true" />
                <span>تتبع حالة شحنتك ومسار المندوب</span>
              </Button>
            </Link>

            <div className="flex flex-col sm:flex-row gap-3">
              <Link href="/products" className="flex-1">
                <Button variant="luxury" size="default" className="w-full gap-2 font-bold cursor-pointer min-h-[46px]">
                  <ShoppingBag className="w-4 h-4" aria-hidden="true" />
                  <span>متابعة تسوق التشكيلة</span>
                </Button>
              </Link>

              <Button
                variant="outline"
                size="default"
                onClick={handlePrint}
                className="gap-2 text-xs font-semibold cursor-pointer min-h-[46px]"
              >
                <Printer className="w-4 h-4" aria-hidden="true" />
                <span>طباعة إشعار الطلب</span>
              </Button>
            </div>
          </div>
        </div>

        {/* Right Column: Order Invoice Snapshot (5 cols) */}
        <div className="md:col-span-5">
          <Card className="border border-border/80 bg-card/90 shadow-md">
            <CardHeader className="border-b border-border/50 pb-3">
              <CardTitle as="h2" className="text-sm font-bold flex items-center gap-2">
                <Package className="h-4 w-4 text-primary" aria-hidden="true" />
                <span>فاتورة المنتجات</span>
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-4 pt-4 text-xs">
              {order?.items && order.items.length > 0 ? (
                <div className="divide-y divide-border/40 max-h-[260px] overflow-y-auto pr-1">
                  {order.items.map((item, idx) => (
                    <div key={item.orderItemId || idx} className="py-2.5 first:pt-0 flex justify-between items-center">
                      <div>
                        <p className="font-bold text-foreground">{item.productNameAr}</p>
                        <p className="text-[10px] text-muted-foreground font-mono">
                          {item.quantity} × {item.unitPrice.toLocaleString('ar-EG')} ج.م
                        </p>
                      </div>
                      <span className="font-black text-foreground">
                        {item.totalPrice.toLocaleString('ar-EG')} ج.م
                      </span>
                    </div>
                  ))}
                </div>
              ) : (
                <p className="text-muted-foreground text-xs py-2">
                  تم تسجيل البنود وتجهيز بوليصة الشحن بنجاح.
                </p>
              )}

              <div className="space-y-2 pt-3 border-t border-border/50">
                {order && (
                  <>
                    <div className="flex justify-between text-muted-foreground">
                      <span>المجموع الفرعي:</span>
                      <span className="font-bold text-foreground">
                        {order.subtotal.toLocaleString('ar-EG')} ج.م
                      </span>
                    </div>
                    <div className="flex justify-between text-muted-foreground">
                      <span>مصاريف الشحن:</span>
                      <span className="font-bold text-foreground">
                        {order.shippingFee === 0 ? 'مجاني' : `${order.shippingFee.toLocaleString('ar-EG')} ج.م`}
                      </span>
                    </div>
                  </>
                )}

                <div className="flex justify-between items-baseline pt-2 border-t border-border font-black text-sm text-foreground">
                  <span>{paymentDisplay.totalLabel}</span>
                  <span className="text-lg text-primary font-black">
                    {order ? `${order.totalAmount.toLocaleString('ar-EG')} ج.م` : 'بانتظار تأكيد الفاتورة'}
                  </span>
                </div>
              </div>
            </CardContent>
          </Card>
        </div>
      </div>
    </div>
  );
}

export default function OrderSuccessPage() {
  return (
    <div className="min-h-screen bg-background">
      <Suspense
        fallback={
          <div className="min-h-[50vh] flex items-center justify-center text-xs text-muted-foreground">
            جاري تحميل تفاصيل الطلب…
          </div>
        }
      >
        <OrderSuccessContent />
      </Suspense>
    </div>
  );
}
