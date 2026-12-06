import React from 'react';
import Link from 'next/link';
import { ArrowLeft, Home, ShoppingBag, Sparkles } from 'lucide-react';
import { Button } from '@/components/ui/Button';

export default function NotFound() {
  return (
    <div className="min-h-[70vh] flex flex-col items-center justify-center px-4 sm:px-6 lg:px-8 py-16 bg-[#0E0F11] text-[#FAF9F6] text-center" dir="rtl">
      <div className="max-w-md w-full space-y-6">
        {/* Eyebrow Badge */}
        <div className="inline-flex items-center gap-2 rounded-full border border-[#C5A059]/30 bg-[#C5A059]/10 px-3.5 py-1 text-xs font-semibold text-[#C5A059]">
          <Sparkles className="w-3.5 h-3.5" />
          <span>خطأ 404 — صفحة غير موجودة</span>
        </div>

        {/* Big Code */}
        <div className="space-y-2">
          <span className="font-mono text-7xl sm:text-8xl font-black text-[#C5A059]/40 tracking-wider">
            404
          </span>
          <h1 className="text-2xl sm:text-3xl font-bold text-white tracking-tight text-balance">
            عذراً، لم نتمكن من العثور على هذه الصفحة
          </h1>
          <p className="text-xs sm:text-sm text-zinc-400 leading-relaxed text-pretty max-w-sm mx-auto">
            قد يكون الرابط الذي اتبعته غير صحيح أو تم نقل القطعة إلى قسم آخر في الكتالوج.
          </p>
        </div>

        {/* Action Buttons */}
        <div className="flex flex-col sm:flex-row items-center justify-center gap-3 pt-2">
          <Link href="/products" className="w-full sm:w-auto">
            <Button
              variant="luxury"
              size="lg"
              className="w-full sm:w-auto gap-2 bg-[#C5A059] text-[#0E0F11] font-bold text-xs hover:bg-[#D4BC9A] shadow-xs"
            >
              <ShoppingBag className="w-4 h-4" />
              <span>تصفح الكتالوج الفاخر</span>
            </Button>
          </Link>
          <Link href="/" className="w-full sm:w-auto">
            <Button
              variant="outline"
              size="lg"
              className="w-full sm:w-auto gap-2 border-white/10 text-zinc-300 hover:text-white hover:bg-white/5 text-xs font-semibold"
            >
              <Home className="w-4 h-4" />
              <span>العودة للرئيسية</span>
            </Button>
          </Link>
        </div>
      </div>
    </div>
  );
}
