import React from 'react';
import { Check, X, ShieldAlert, Sparkles, Gem, ArrowLeft } from 'lucide-react';
import Link from 'next/link';
import { Button } from '@/components/ui/Button';

const COMPARISON_ROWS = [
  {
    feature: 'جودة الخامات والتشطيب',
    market: 'خامات ضعيفة تتقشر أو تتلف سريعاً بعد أسابيع قليلة من الاستخدام',
    varellion: 'فرز يدوي دقيق لكل قطعة قبل الشحن لضمان أفضل خامة وتشطيب متين يدوم طويلاً',
  },
  {
    feature: 'ماكينة وحركة الساعات',
    market: 'ماكينات غير موثوقة تفتقر للدقة وتتوقف مع الاستخدام اليومي',
    varellion: 'ماكينات كوارتز عملية ومختبرة بدقة عالية مع بطاريات ممتازة تدوم طويلاً',
  },
  {
    feature: 'المحافظ وحاملات البطاقات',
    market: 'خامات رديئة تتشقق سريعاً مع خياطة ضعيفة غير مريحة في الحمل',
    varellion: 'جلود متينة ومريحة في الجيب بتقفيل خياطة مزدوج ومساحات عملية للبطاقات',
  },
  {
    feature: 'مطابقة الصور للواقع',
    market: 'صور دعائية معدلة لا تعبر عن المنتج الفعلي عند الاستلام',
    varellion: 'تصوير حقيقي وواقعي للمنتج — ما تراه في الصور هو تماماً ما تستلمه بيدك',
  },
  {
    feature: 'حق المعاينة والأمان',
    market: 'دفع مسبق إجباري واستلام طرد مغلق دون إمكانية فتحه أو فحصه',
    varellion: 'افتح الشحنة وافحص ساعتك أو محفظتك بالكامل مع المندوب قبل سداد أي مبلغ',
  },
];

export function CraftsmanshipComparison() {
  return (
    <section className="w-full py-16 sm:py-24 px-4 sm:px-6 lg:px-8 border-b border-white/10 bg-obsidian-900">
      <div className="container mx-auto max-w-5xl space-y-12">
        <div className="text-center space-y-3 max-w-2xl mx-auto">
          <div className="inline-flex items-center gap-2 rounded-full border border-gold-500/30 bg-gold-500/10 px-3.5 py-1 text-xs font-semibold text-gold-500">
            <Gem className="w-3.5 h-3.5" />
            <span>معايير الاختيار والجودة</span>
          </div>
          <h2 className="text-2xl sm:text-3xl lg:text-4xl font-bold text-white tracking-tight text-balance">
            لماذا تختار VARELLION بثقة تامة؟
          </h2>
          <p className="text-xs sm:text-sm text-zinc-400 leading-relaxed text-pretty">
            ننتقي كل قطعة بعناية فائقة من حيث الخامة والتشطيب، ونمنحك الحق الكامل في الفحص والمعاينة قبل سداد أي مبلغ.
          </p>
        </div>

        {/* Comparison Table / Cards */}
        <div className="overflow-hidden rounded-2xl border border-white/10 bg-obsidian-850 shadow-sm">
          <div className="grid grid-cols-1 md:grid-cols-12 border-b border-white/10 text-xs font-bold divide-y md:divide-y-0 md:divide-x md:divide-x-reverse divide-white/10">
            <div className="p-4 md:col-span-4 bg-obsidian-900 text-zinc-400 flex items-center">
              <span>وجه المقارنة</span>
            </div>
            <div className="p-4 md:col-span-4 bg-rose-500/5 text-rose-300 flex items-center gap-1.5">
              <ShieldAlert className="w-4 h-4 text-rose-400 shrink-0" />
              <span>البدائل الشائعة في السوق</span>
            </div>
            <div className="p-4 md:col-span-4 bg-gold-500/10 text-gold-500 flex items-center gap-1.5">
              <Sparkles className="w-4 h-4 text-gold-500 shrink-0" />
              <span>معايير اختيار VARELLION</span>
            </div>
          </div>

          <div className="divide-y divide-white/5 text-xs sm:text-sm">
            {COMPARISON_ROWS.map((row, idx) => (
              <div
                key={idx}
                className="grid grid-cols-1 md:grid-cols-12 divide-y md:divide-y-0 md:divide-x md:divide-x-reverse divide-white/5 hover:bg-white/[0.02] transition-colors"
              >
                {/* Feature Name */}
                <div className="p-4 md:col-span-4 font-semibold text-white bg-obsidian-950/50 flex items-center">
                  <span>{row.feature}</span>
                </div>

                {/* Market Flaw */}
                <div className="p-4 md:col-span-4 text-zinc-400 flex items-start gap-2.5">
                  <div className="p-1 rounded-full bg-rose-500/10 text-rose-400 shrink-0 mt-0.5">
                    <X className="w-3.5 h-3.5" />
                  </div>
                  <span className="leading-relaxed">{row.market}</span>
                </div>

                {/* VARELLION Advantage */}
                <div className="p-4 md:col-span-4 text-white font-medium flex items-start gap-2.5 bg-gold-500/[0.03]">
                  <div className="p-1 rounded-full bg-emerald-500/10 text-emerald-400 shrink-0 mt-0.5">
                    <Check className="w-3.5 h-3.5" />
                  </div>
                  <span className="leading-relaxed text-zinc-200">{row.varellion}</span>
                </div>
              </div>
            ))}
          </div>
        </div>

        {/* Action Callout */}
        <div className="flex flex-col sm:flex-row items-center justify-between gap-4 p-5 rounded-xl border border-white/10 bg-obsidian-950">
          <div className="text-start">
            <h3 className="font-bold text-white text-sm sm:text-base">
              لا تثق في الكلام فقط.. عاين وافحص بنفسك قبل الدفع
            </h3>
            <p className="text-xs text-zinc-400 mt-0.5">
              شحن مؤمن لـ 27 محافظة في مصر مع إمكانية فتح الشحنة بحضور المندوب.
            </p>
          </div>
          <Link href="/products">
            <Button
              variant="luxury"
              size="sm"
              className="gap-2 shrink-0 text-xs font-bold"
            >
              <span>تسوق التشكيلة الفاخرة</span>
              <ArrowLeft className="w-3.5 h-3.5" />
            </Button>
          </Link>
        </div>
      </div>
    </section>
  );
}
