import React from 'react';
import { PackageSearch, SearchCheck, ShieldCheck } from 'lucide-react';

const STEPS = [
  {
    step: '01',
    title: 'اختر قطعتك وأكّد بياناتك',
    description: 'تصفح التشكيلة، اختر ساعتك أو محفظتك الاستثنائية المفضلة، وسجل طلبك في دقيقة بدون دفع أي مبالغ مقدماً.',
    icon: PackageSearch,
  },
  {
    step: '02',
    title: 'عاين وافحص القطعة مع المندوب',
    description: 'يصلك مندوب الشحن لباب بيتك، يمنحك كامل الوقت لفتح الشحنة، فحص دقة الماكينة وخامة الجلد، وتجربتها على معصمك.',
    icon: SearchCheck,
  },
  {
    step: '03',
    title: 'ارتدِ قطعتك وادفع نقداً عند الرضا',
    description: 'إذا نالت القطعة إعجابك الكامل، سدد قيمتها نقداً للمندوب مع حصولك على فاتورة رسمية وضمان استبدال واسترجاع 14 يوماً.',
    icon: ShieldCheck,
  },
];

export function HowItWorks() {
  return (
    <section className="w-full py-16 sm:py-24 px-4 sm:px-6 lg:px-8 border-b border-white/10 bg-[#0E0F11]">
      <div className="container mx-auto max-w-6xl space-y-12">
        <div className="text-center space-y-3 max-w-2xl mx-auto">
          <div className="inline-flex items-center gap-2 rounded-full border border-[#C5A059]/30 bg-[#C5A059]/10 px-3.5 py-1 text-xs font-semibold text-[#C5A059]">
            <span>بساطة وثقة مطلقة</span>
          </div>
          <h2 className="text-2xl sm:text-3xl lg:text-4xl font-bold text-white tracking-tight text-balance">
            تجربة شراء آمنة خالية من أي مخاطرة
          </h2>
          <p className="text-xs sm:text-sm text-zinc-400 leading-relaxed text-pretty">
            صممنا رحلة الشراء لتضمن لك أعلى درجات الطمأنينة قبل سداد أي جنيه.
          </p>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-6 relative">
          {STEPS.map((item, idx) => {
            const Icon = item.icon;
            return (
              <div
                key={idx}
                className="relative rounded-2xl border border-white/10 bg-[#141619] p-6 sm:p-8 space-y-4 hover:border-[#C5A059]/40 transition-colors group"
              >
                {/* Step indicator header */}
                <div className="flex items-center justify-between">
                  <span className="font-mono text-2xl font-bold text-[#C5A059]/40 group-hover:text-[#C5A059] transition-colors">
                    {item.step}
                  </span>
                  <div className="p-3 rounded-xl bg-[#1A1D20] text-[#C5A059] border border-white/5">
                    <Icon className="w-5 h-5" />
                  </div>
                </div>

                {/* Content */}
                <div className="space-y-2 text-start">
                  <h3 className="text-lg font-bold text-white">
                    {item.title}
                  </h3>
                  <p className="text-xs sm:text-sm text-zinc-400 leading-relaxed">
                    {item.description}
                  </p>
                </div>
              </div>
            );
          })}
        </div>
      </div>
    </section>
  );
}
