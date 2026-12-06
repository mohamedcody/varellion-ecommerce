'use client';

import React, { useState } from 'react';
import { ChevronDown, HelpCircle } from 'lucide-react';

const FAQS = [
  {
    q: 'هل يمكنني بالفعل فتح الشحنة ومعاينة الساعة قبل دفع أي مبلغ للمندوب؟',
    a: 'نعم بكل تأكيد! يحق لك قانوناً وبموجب سياستنا الصارمة فتح الطرد وفحص الساعة أو المحفظة والتأكد من خاماتها، مطابقتها للمواصفات، وتجربتها على يدك بحضور المندوب قبل دفع أي جنيه. إذا لم تنل رضاك التام، تعيدها للمندوب فوراً دون أي إحراج.',
  },
  {
    q: 'ماذا يحدث إذا استلمت القطعة وأردت استبدالها أو إرجاعها لاحقاً؟',
    a: 'نضمن لك حق الاستبدال والاسترجاع الكامل خلال 14 يوماً من تاريخ الاستلام وفقاً للائحة جهاز حماية المستهلك المصري، طالما أن القطعة بحالتها الأصلية وغير مستخدمة ومعها علبتها وكافة ملحقاتها.',
  },
  {
    q: 'إزاي أضمن كواليتي وخامة المحافظ والإكسسوارات؟',
    a: 'بنختار محافظ وإكسسوارات بخامات ممتازة وتقفيل عالي الجودة يدوم معاك، والأهم إنك مش هتدفع بناءً على كلامنا: بتفتح الشحنة مع المندوب وتفحص خامة المحفظة وملمسها وخياطتها بنفسك قبل ما تدفع أي جنيه.',
  },
  {
    q: 'إيه اللي يضمن لي دقة وشغل الساعات المعروضة؟',
    a: 'كل ساعة بنفرزها وبنجرب حركتها وعقاربها وبطاريتها قبل ما تطلع في الشحن، ومعاك حق فحص الساعة وتجربتها على معصمك أول ما المندوب يوصلك، ومعاك كمان ضمان استبدال واسترجاع 14 يوم.',
  },
  {
    q: 'كم تستغرق مدة توصيل الطلب لمحافظتي؟',
    a: 'يستغرق الشحن لمحافظات القاهرة والجيزة والإسكندرية من 24 إلى 48 ساعة كحد أقصى، وباقي محافظات الدلتا والقناة والصعيد من يومين إلى 3 أيام عمل، مع اتصال مسبق من المندوب لتنسيق الميعاد المناسب لك.',
  },
  {
    q: 'هل أحتاج لبطاقة بنكية لإتمام الطلب؟',
    a: 'لا، الدفع عند الاستلام (Cash on Delivery) هو الخيار الأساسي والمتاح لجميع عملائنا في الـ 27 محافظة بدون أي مصاريف إضافية أو دفع مسبق.',
  },
];

export function HomeFaq() {
  const [openIdx, setOpenIdx] = useState<number | null>(0);

  const toggle = (idx: number) => {
    setOpenIdx((prev) => (prev === idx ? null : idx));
  };

  return (
    <section className="w-full py-16 sm:py-24 px-4 sm:px-6 lg:px-8 border-b border-white/10 bg-[#0E0F11]">
      <div className="container mx-auto max-w-4xl space-y-10">
        <div className="text-center space-y-3 max-w-2xl mx-auto">
          <div className="inline-flex items-center gap-2 rounded-full border border-[#C5A059]/30 bg-[#C5A059]/10 px-3.5 py-1 text-xs font-semibold text-[#C5A059]">
            <HelpCircle className="w-3.5 h-3.5" />
            <span>إجابات واضحة لجميع استفساراتك</span>
          </div>
          <h2 className="text-2xl sm:text-3xl lg:text-4xl font-bold text-white tracking-tight text-balance">
            الأسئلة الشائعة وحسم التردد
          </h2>
          <p className="text-xs sm:text-sm text-zinc-400 leading-relaxed text-pretty">
            كل ما تحتاج معرفته عن سياسة المعاينة، جودة الموديلات، وسرعة الشحن.
          </p>
        </div>

        {/* Accordion List */}
        <div className="space-y-3">
          {FAQS.map((faq, idx) => {
            const isOpen = openIdx === idx;
            return (
              <div
                key={idx}
                className="rounded-xl border border-white/10 bg-[#141619] overflow-hidden transition-colors"
              >
                <button
                  type="button"
                  onClick={() => toggle(idx)}
                  className="w-full p-4 sm:p-5 flex items-center justify-between text-start gap-4 hover:bg-white/[0.02] transition-colors focus:outline-hidden"
                  aria-expanded={isOpen}
                >
                  <span className="font-bold text-sm sm:text-base text-white">
                    {faq.q}
                  </span>
                  <div
                    className={`p-1.5 rounded-lg bg-white/5 text-zinc-400 transition-transform duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] ${
                      isOpen ? 'rotate-180 text-[#C5A059]' : ''
                    }`}
                  >
                    <ChevronDown className="w-4 h-4" />
                  </div>
                </button>

                {isOpen && (
                  <div className="px-4 pb-5 sm:px-5 sm:pb-6 text-xs sm:text-sm text-zinc-300 leading-relaxed border-t border-white/5 pt-3 animate-in fade-in duration-300">
                    {faq.a}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </div>
    </section>
  );
}
