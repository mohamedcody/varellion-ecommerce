import React from 'react';
import { Star, CheckCircle2, Quote, MapPin } from 'lucide-react';

const REVIEWS = [
  {
    name: 'م. أحمد الشناوي',
    role: 'مهندس معماري',
    location: 'المعادي، القاهرة',
    product: 'ساعة VARELLION Emerald Chronograph',
    rating: 5,
    comment:
      'أول مرة أشتري ساعة أونلاين وأكون مرتاح بالشكل ده. المندوب انتظر لما فتحت العلبة وشوفت لمعة الفولاذ ووزن الساعة المحترم وخامتها الفاخرة. استلمت وأنا واثق بنسبة 100%.',
    date: 'منذ أسبوعين',
  },
  {
    name: 'د. طارق المرشدي',
    role: 'طبيب جراح',
    location: 'سموحة، الإسكندرية',
    product: 'محفظة جلد طبيعي كلاسيك وحاملة بطاقات',
    rating: 5,
    comment:
      'ريحة الجلد الطبيعي باينة من أول لحظة، والخياطة المزدوجة دقيقة جداً. الحجم مثالي في الجيب وما بياخدش مساحة. شكراً على الالتزام بحق المعاينة.',
    date: 'منذ شهر',
  },
  {
    name: 'كريم الباز',
    role: 'رائد أعمال',
    location: 'حي الجامعة، المنصورة',
    product: 'ساعة VARELLION Obsidian Royal',
    rating: 5,
    comment:
      'الساعة شيك جداً وبتلفت النظر في أي اجتماع رسمي. الشحن وصلني في أقل من 48 ساعة لباب بيتي في المنصورة. خدمة محترمة تستاهل كل التقدير.',
    date: 'منذ 3 أسابيع',
  },
];

export function CustomerReviews() {
  return (
    <section className="w-full py-16 sm:py-24 px-4 sm:px-6 lg:px-8 border-b border-white/10 bg-[#111317]">
      <div className="container mx-auto max-w-6xl space-y-12">
        <div className="text-center space-y-3 max-w-2xl mx-auto">
          <div className="inline-flex items-center gap-2 rounded-full border border-[#C5A059]/30 bg-[#C5A059]/10 px-3.5 py-1 text-xs font-semibold text-[#C5A059]">
            <CheckCircle2 className="w-3.5 h-3.5" />
            <span>تجارب حقيقية موثقة</span>
          </div>
          <h2 className="text-2xl sm:text-3xl lg:text-4xl font-bold text-white tracking-tight text-balance">
            ماذا يقول عملاؤنا بعد فحص القطع واستلامها؟
          </h2>
          <p className="text-xs sm:text-sm text-zinc-400 leading-relaxed text-pretty">
            أكثر من 1,500 عميل في مختلف محافظات مصر وثقوا في VARELLION واستفادوا من ميزة المعاينة قبل الدفع.
          </p>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
          {REVIEWS.map((rev, idx) => (
            <div
              key={idx}
              className="rounded-2xl border border-white/10 bg-[#161920] p-6 space-y-4 text-start flex flex-col justify-between hover:border-white/20 transition-colors shadow-sm"
            >
              <div className="space-y-3">
                {/* Star rating */}
                <div className="flex items-center gap-1 text-[#C5A059]">
                  {Array.from({ length: rev.rating }).map((_, i) => (
                    <Star key={i} className="w-4 h-4 fill-current" />
                  ))}
                </div>

                {/* Comment quote */}
                <p className="text-xs sm:text-sm text-zinc-200 leading-relaxed">
                  "{rev.comment}"
                </p>
              </div>

              {/* Author footer */}
              <div className="pt-4 border-t border-white/5 space-y-1.5">
                <div className="flex items-center justify-between">
                  <h4 className="font-bold text-sm text-white">{rev.name}</h4>
                  <span className="text-[11px] text-zinc-500 font-mono">{rev.date}</span>
                </div>
                <div className="flex items-center gap-3 text-xs text-zinc-400">
                  <span className="flex items-center gap-1">
                    <MapPin className="w-3 h-3 text-[#C5A059]" />
                    {rev.location}
                  </span>
                  <span>•</span>
                  <span className="text-emerald-400 flex items-center gap-0.5">
                    <CheckCircle2 className="w-3 h-3" />
                    شراء مؤكد
                  </span>
                </div>
                <p className="text-[11px] text-zinc-500 truncate pt-1">
                  القطعة: {rev.product}
                </p>
              </div>
            </div>
          ))}
        </div>
      </div>
    </section>
  );
}
