import React from 'react';
import { Check, X, ShieldAlert, Sparkles, Gem, ArrowLeft } from 'lucide-react';
import Link from 'next/link';
import { Button } from '@/components/ui/Button';

const COMPARISON_ROWS = [
  {
    feature: 'فرز وماتريال الخامات',
    market: 'بضاعة عشوائية، خامات خفيفة ورخيصة بتتقشر أو تصدي وتتكسر بعد كام أسبوع',
    varellion: 'فرز يدوي دقيق لكل قطعة قبل الشحن.. بنختار أنضف خامات وتشطيب متين بيعيش معاك',
  },
  {
    feature: 'مواتير وحركة الساعات',
    market: 'ماكينات مجهولة وضعيفة بتقدم وتأخر وتقف فجأة مع أقل حركة',
    varellion: 'مواتير كوارتز عملية مجربة بدقة عالية وبطاريات ممتازة تدوم طويلاً',
  },
  {
    feature: 'المحافظ وحوامل البطاقات',
    market: 'خامات رديئة بتفرول وتشقق وسوست ضعيفة بتعلق من أول استخدام',
    varellion: 'خامات جلدية متينة ومريحة في الجيب مع تقفيل خياطة متين ومساحات واسعة للكروت',
  },
  {
    feature: 'مطابقة الصور للواقع',
    market: 'صور إعلانات من النت فوتوشوب، ولما تستلم تلاقي حاجة تانية خالص وتتصدم',
    varellion: 'تصوير حقيقي وواقعي للمنتج.. اللي بتشوفه في الصور هو اللي بتستلمه في إيدك 100%',
  },
  {
    feature: 'حق المعاينة والأمان',
    market: 'دفع إجباري مقدماً واستلام طرد مقفول بدون أي حق لفتحه أو معاينته',
    varellion: 'افتح الشحنة براحتك وافحص ساعتك ومحفظتك مع المندوب قبل ما تدفع ولا مليم',
  },
];

export function CraftsmanshipComparison() {
  return (
    <section className="w-full py-16 sm:py-24 px-4 sm:px-6 lg:px-8 border-b border-white/10 bg-[#111317]">
      <div className="container mx-auto max-w-5xl space-y-12">
        <div className="text-center space-y-3 max-w-2xl mx-auto">
          <div className="inline-flex items-center gap-2 rounded-full border border-[#C5A059]/30 bg-[#C5A059]/10 px-3.5 py-1 text-xs font-semibold text-[#C5A059]">
            <Gem className="w-3.5 h-3.5" />
            <span>معايير الاختيار والجودة</span>
          </div>
          <h2 className="text-2xl sm:text-3xl lg:text-4xl font-bold text-white tracking-tight text-balance">
            ليه تشتري من VARELLION وأنت مطمن؟
          </h2>
          <p className="text-xs sm:text-sm text-zinc-400 leading-relaxed text-pretty">
            مش بنبيع وخلاص.. بننزل بنفسنا ننقي لك أنضف كواليتي وتشطيب بالسوق وبنديك كامل الحق في الفحص والمعاينة قبل الدفع.
          </p>
        </div>

        {/* Comparison Table / Cards */}
        <div className="overflow-hidden rounded-2xl border border-white/10 bg-[#161920] shadow-sm">
          <div className="grid grid-cols-1 md:grid-cols-12 border-b border-white/10 text-xs font-bold divide-y md:divide-y-0 md:divide-x md:divide-x-reverse divide-white/10">
            <div className="p-4 md:col-span-4 bg-[#111317] text-zinc-400 flex items-center">
              <span>وجه المقارنة</span>
            </div>
            <div className="p-4 md:col-span-4 bg-rose-500/5 text-rose-300 flex items-center gap-1.5">
              <ShieldAlert className="w-4 h-4 text-rose-400 shrink-0" />
              <span>البدائل الشائعة في السوق</span>
            </div>
            <div className="p-4 md:col-span-4 bg-[#C5A059]/10 text-[#C5A059] flex items-center gap-1.5">
              <Sparkles className="w-4 h-4 text-[#C5A059] shrink-0" />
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
                <div className="p-4 md:col-span-4 font-semibold text-white bg-[#111317]/50 flex items-center">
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
                <div className="p-4 md:col-span-4 text-white font-medium flex items-start gap-2.5 bg-[#C5A059]/[0.03]">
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
        <div className="flex flex-col sm:flex-row items-center justify-between gap-4 p-5 rounded-xl border border-white/10 bg-[#0E0F11]">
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
