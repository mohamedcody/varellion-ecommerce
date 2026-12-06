'use client';

import React, { Suspense, useState } from 'react';
import { useRouter, useSearchParams } from 'next/navigation';
import { Button } from '@/components/ui/Button';
import { ShieldCheck, AlertTriangle, CheckCircle2, Loader2 } from 'lucide-react';

function MockPaymobContent() {
  const router = useRouter();
  const searchParams = useSearchParams();

  const orderNumber = searchParams.get('orderNumber') || 'VAR-PENDING';
  const amount = searchParams.get('amount') || '0';
  const customerName = searchParams.get('customerName') || 'عميل VARELLION';

  const [loadingAction, setLoadingAction] = useState<'success' | 'failure' | null>(null);

  const handleSimulateSuccess = () => {
    setLoadingAction('success');
    setTimeout(() => {
      router.push(
        `/checkout/callback?success=true&orderNumber=${encodeURIComponent(
          orderNumber
        )}&transactionId=PAYMOB_TXN_${Date.now()}`
      );
    }, 1200);
  };

  const handleSimulateFailure = () => {
    setLoadingAction('failure');
    setTimeout(() => {
      router.push(
        `/checkout/callback?success=false&orderNumber=${encodeURIComponent(
          orderNumber
        )}&errorMessage=${encodeURIComponent('تم رفض العملية من البنك: رصيد غير كافٍ أو خطأ في كود OTP')}`
      );
    }, 1000);
  };

  const handleCancel = () => {
    router.push('/checkout');
  };

  return (
    <div className="min-h-screen bg-obsidian-950 text-white flex items-center justify-center p-4">
      <div className="max-w-md w-full space-y-4 text-start">
        {/* Simulator Banner */}
        <div className="bg-amber-500/15 border border-amber-500/30 text-amber-300 p-3 rounded-xl text-xs flex items-center gap-2">
          <AlertTriangle className="h-4 w-4 shrink-0 text-amber-400" aria-hidden="true" />
          <span>
            <strong>بيئة محاكاة تجريبية (Paymob Sandbox Simulator):</strong> لاختبار دورة الدفع بنجاح وفشل دون سحب رصيد حقيقي.
          </span>
        </div>

        {/* Paymob Styled Container */}
        <div className="bg-obsidian-900 rounded-2xl border border-obsidian-800 shadow-2xl overflow-hidden">
          {/* Header */}
          <div className="bg-gradient-to-r from-obsidian-950 to-obsidian-850 p-5 text-white border-b border-obsidian-800">
            <div className="flex items-center justify-between mb-3">
              <div className="flex items-center gap-2 font-black tracking-wider text-lg">
                <ShieldCheck className="h-6 w-6 text-gold-500" aria-hidden="true" />
                <span className="font-cinzel font-bold text-gold-500">PAYMOB CHECKOUT</span>
              </div>
              <span className="text-[10px] bg-white/10 font-mono px-2 py-0.5 rounded text-white/80 border border-white/15">
                3D-Secure 2.0
              </span>
            </div>

            <div className="text-xs text-white/80 flex justify-between items-baseline">
              <span>المتجر: <strong className="text-white font-cinzel">VARELLION Luxury</strong></span>
              <span className="font-mono text-sm font-bold text-gold-500">
                {Number(amount).toLocaleString('ar-EG')} ج.م
              </span>
            </div>
          </div>

          {/* Body */}
          <div className="p-6 space-y-5 text-xs text-white/80">
            <div className="space-y-2 bg-obsidian-950/80 p-3.5 rounded-xl border border-obsidian-800">
              <div className="flex justify-between">
                <span className="text-white/50">رقم الطلب:</span>
                <span className="font-mono text-white font-bold">{orderNumber}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-white/50">اسم العميل:</span>
                <span className="text-white">{customerName}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-white/50">القنوات المقبولة:</span>
                <span className="text-gold-500 font-semibold">Visa / Mastercard / Meeza / Wallets</span>
              </div>
            </div>

            {/* Test Action Buttons */}
            <div className="space-y-3 pt-2">
              <Button
                type="button"
                onClick={handleSimulateSuccess}
                disabled={loadingAction !== null}
                className="w-full bg-emerald-600 hover:bg-emerald-500 text-white font-bold py-3 text-xs flex items-center justify-center gap-2 cursor-pointer min-h-[44px]"
              >
                {loadingAction === 'success' ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                    <span>جاري معالجة موافقة البنك…</span>
                  </>
                ) : (
                  <>
                    <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                    <span>محاكاة دفع ناجح (3D Secure Approved)</span>
                  </>
                )}
              </Button>

              <Button
                type="button"
                onClick={handleSimulateFailure}
                disabled={loadingAction !== null}
                className="w-full bg-rose-600/80 hover:bg-rose-600 text-white font-bold py-3 text-xs flex items-center justify-center gap-2 cursor-pointer min-h-[44px]"
              >
                {loadingAction === 'failure' ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                    <span>جاري تسجيل رفض البنك…</span>
                  </>
                ) : (
                  <>
                    <AlertTriangle className="h-4 w-4" aria-hidden="true" />
                    <span>محاكاة فشل العملية (Card Declined / OTP Error)</span>
                  </>
                )}
              </Button>

              <button
                type="button"
                onClick={handleCancel}
                disabled={loadingAction !== null}
                className="w-full text-center text-white/60 hover:text-white text-xs py-2 cursor-pointer underline"
              >
                إلغاء المعاملة والرجوع لسلة الشراء
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}

export function MockPaymobClient() {
  return (
    <Suspense
      fallback={
        <div className="min-h-screen bg-obsidian-950 flex items-center justify-center text-white text-xs">
          جاري فتح بوابة الدفع…
        </div>
      }
    >
      <MockPaymobContent />
    </Suspense>
  );
}
