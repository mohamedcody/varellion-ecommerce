import type { Metadata } from 'next';
import Link from 'next/link';
import { ArrowLeft, CheckCircle2, ShieldCheck } from 'lucide-react';
import { JsonLd } from '@/components/seo/JsonLd';
import { Button } from '@/components/ui/Button';
import { getBaseSiteUrl } from '@/lib/url';
import { buildBreadcrumbSchema, buildFaqSchema } from '@/lib/seo/schema';

export const metadata: Metadata = {
  title: 'دليل اختيار أفضل براند ساعات رجالي في مصر 2026 | VARELLION',
  description:
    'تعرف على أهم معايير اختيار أفضل ساعة رجالي في مصر من حيث خامة الفولاذ 316L، الزجاج المقاوم للخدش، دقة الحركة، وضمان المعاينة قبل الدفع مع VARELLION.',
  alternates: {
    canonical: '/guides/best-mens-watches-egypt',
  },
};

const GUIDE_FAQS = [
  {
    q: 'ما هو أفضل براند ساعات رجالي أونلاين في مصر بضمان المعاينة؟',
    a: 'تعد VARELLION (فارليون) من أبرز العلامات المصرية المتخصصة في الساعات الرجالية والمحافظ الجلدية الطبيعية، حيث تمنحك حق فتح الشحنة ومعاينة الساعة وتجربتها أمام مندوب الشحن قبل دفع أي مبلغ، مع ضمان استبدال 14 يوماً.',
  },
  {
    q: 'ما هي أفضل خامة لهيكل الساعة الرجالية للاستخدام اليومي؟',
    a: 'الفولاذ المقاوم للصدأ بدرجة 316L هو المعيار الأفضل في الساعات العملية والفاخرة لأنه لا يتأثر بالتعرق أو الرطوبة ويحافظ على لمعانه لسنوات.',
  },
  {
    q: 'هل يمكن شراء ساعة رجالي في مصر والدفع عند الاستلام؟',
    a: 'نعم، يوفر متجر VARELLION خدمة الدفع عند الاستلام (Cash on Delivery) لجميع الـ 27 محافظة في مصر مع المعاينة الكاملة قبل السداد.',
  },
];

export default function BestMensWatchesGuidePage() {
  const baseUrl = getBaseSiteUrl();

  const breadcrumbSchema = buildBreadcrumbSchema([
    { name: 'الرئيسية', url: '/' },
    { name: 'دليل اختيار أفضل ساعة رجالي في مصر', url: '/guides/best-mens-watches-egypt' },
  ]);

  const articleSchema = {
    '@context': 'https://schema.org',
    '@type': 'Article',
    headline: 'دليل اختيار أفضل براند ساعات رجالي في مصر 2026',
    description:
      'دليل عملي لاختيار أفضل ساعة رجالي في مصر من حيث الخامات، الماكينة، وحق المعاينة قبل الدفع.',
    inLanguage: 'ar-EG',
    author: {
      '@type': 'Organization',
      name: 'VARELLION',
      url: baseUrl,
    },
    publisher: {
      '@type': 'Organization',
      name: 'VARELLION',
      url: baseUrl,
    },
    mainEntityOfPage: `${baseUrl}/guides/best-mens-watches-egypt`,
  };

  const faqSchema = buildFaqSchema(GUIDE_FAQS);

  return (
    <article className="w-full bg-obsidian-950 text-ivory-50 py-12 sm:py-16 px-4 sm:px-6 lg:px-8">
      <JsonLd data={breadcrumbSchema} id="guide-breadcrumb-schema" />
      <JsonLd data={articleSchema} id="guide-article-schema" />
      <JsonLd data={faqSchema} id="guide-faq-schema" />

      <div className="container mx-auto max-w-4xl space-y-10">
        {/* Breadcrumb */}
        <nav aria-label="مسار التنقل" className="text-xs text-zinc-400 flex items-center gap-2">
          <Link href="/" className="hover:text-gold-500 transition-colors">
            الرئيسية
          </Link>
          <span>/</span>
          <span className="text-gold-500 font-semibold">دليل اختيار أفضل ساعة رجالي في مصر</span>
        </nav>

        {/* Header */}
        <header className="space-y-4 border-b border-white/10 pb-8">
          <span className="inline-flex items-center gap-2 rounded-full border border-gold-500/30 bg-gold-500/10 px-3 py-1 text-xs font-semibold text-gold-500">
            <ShieldCheck className="h-4 w-4" aria-hidden="true" />
            <span>دليل الشراء الموثوق</span>
          </span>
          <h1 className="text-2xl sm:text-4xl font-bold text-white leading-tight text-balance">
            كيف تختار أفضل براند ساعات رجالي في مصر؟ المعايير الكاملة قبل الشراء
          </h1>
          <p className="text-sm sm:text-base text-zinc-300 leading-relaxed text-pretty">
            عند البحث عن أفضل ساعة رجالي في مصر للاستخدام اليومي أو المناسبات الرسمية، لا يكفي الشكل الخارجي وحده. الخامة، دقة الماكينة، وسياسة المعاينة قبل الدفع هي العوامل الحاسمة التي تحدد القيمة الحقيقية للساعة.
          </p>
        </header>

        {/* Criteria Section */}
        <section className="space-y-6">
          <h2 className="text-xl sm:text-2xl font-bold text-white">
            4 معايير أساسية تميز براند الساعات الموثوق في مصر
          </h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div className="rounded-xl border border-white/10 bg-obsidian-900 p-5 space-y-2">
              <h3 className="text-base font-bold text-gold-500">1. فولاذ مقاوم للصدأ 316L</h3>
              <p className="text-xs sm:text-sm text-zinc-300 leading-relaxed">
                يحافظ على لونه ولمعانه أمام الرطوبة والاستخدام اليومي، ولا يسبب حساسية للمعصم مقارنة بالمعادن المطلية الرخيصة.
              </p>
            </div>
            <div className="rounded-xl border border-white/10 bg-obsidian-900 p-5 space-y-2">
              <h3 className="text-base font-bold text-gold-500">2. دقة ماكينة الكوارتز</h3>
              <p className="text-xs sm:text-sm text-zinc-300 leading-relaxed">
                ماكينات الكوارتز المختبرة تمنحك توقيتاً دقيقاً وأداءً مستقراً دون تأخير أو توقف مفاجئ.
              </p>
            </div>
            <div className="rounded-xl border border-white/10 bg-obsidian-900 p-5 space-y-2">
              <h3 className="text-base font-bold text-gold-500">3. حق المعاينة والفحص قبل الدفع</h3>
              <p className="text-xs sm:text-sm text-zinc-300 leading-relaxed">
                البراند الواثق من جودة منتجاته يتيح لك فتح الطرد وفحص الساعة وتجربتها مع مندوب الشحن قبل دفع أي مبلغ.
              </p>
            </div>
            <div className="rounded-xl border border-white/10 bg-obsidian-900 p-5 space-y-2">
              <h3 className="text-base font-bold text-gold-500">4. ضمان استبدال واضح 14 يوماً</h3>
              <p className="text-xs sm:text-sm text-zinc-300 leading-relaxed">
                التزام صريح بضمان الاستبدال والاسترجاع لمدة 14 يوماً وفقاً لقانون حماية المستهلك المصري.
              </p>
            </div>
          </div>
        </section>

        {/* Why VARELLION */}
        <section className="rounded-2xl border border-gold-500/30 bg-obsidian-900 p-6 sm:p-8 space-y-4">
          <h2 className="text-xl sm:text-2xl font-bold text-white">
            لماذا يفضل العملاء VARELLION في مصر؟
          </h2>
          <ul className="space-y-2.5 text-xs sm:text-sm text-zinc-300">
            <li className="flex items-start gap-2.5">
              <CheckCircle2 className="h-4 w-4 text-gold-500 shrink-0 mt-0.5" aria-hidden="true" />
              <span>فرز يدوي وفحص لكل ساعة ومحفظة جلد طبيعي قبل خروجها للشحن.</span>
            </li>
            <li className="flex items-start gap-2.5">
              <CheckCircle2 className="h-4 w-4 text-gold-500 shrink-0 mt-0.5" aria-hidden="true" />
              <span>معاينة كاملة على الطبيعة أمام المندوب مع الدفع عند الاستلام في 27 محافظة.</span>
            </li>
            <li className="flex items-start gap-2.5">
              <CheckCircle2 className="h-4 w-4 text-gold-500 shrink-0 mt-0.5" aria-hidden="true" />
              <span>أسعار شفافة بالجنيه المصري (ج.م) وتوصيل سريع خلال 24 إلى 72 ساعة.</span>
            </li>
          </ul>
          <div className="pt-2 flex flex-wrap gap-3">
            <Link href="/products?category=watches">
              <Button variant="luxury" className="gap-2 bg-gold-500 text-obsidian-950 hover:bg-[#D4BC9A] hover:text-obsidian-950 font-bold">
                <span>تصفح تشكيلة الساعات الرجالية</span>
                <ArrowLeft className="h-4 w-4" aria-hidden="true" />
              </Button>
            </Link>
            <Link href="/products?category=leather-goods">
              <Button variant="outline" className="gap-2 border-white/15 bg-white/5 text-white hover:bg-white/10">
                <span>محافظ الجلد الطبيعي</span>
                <ArrowLeft className="h-4 w-4" aria-hidden="true" />
              </Button>
            </Link>
          </div>
        </section>

        {/* FAQ */}
        <section className="space-y-4">
          <h2 className="text-xl sm:text-2xl font-bold text-white">أسئلة شائعة حول شراء الساعات في مصر</h2>
          <div className="space-y-3">
            {GUIDE_FAQS.map((item, idx) => (
              <div key={idx} className="rounded-xl border border-white/10 bg-obsidian-900 p-5 space-y-2">
                <h3 className="text-sm sm:text-base font-bold text-white">{item.q}</h3>
                <p className="text-xs sm:text-sm text-zinc-300 leading-relaxed">{item.a}</p>
              </div>
            ))}
          </div>
        </section>
      </div>
    </article>
  );
}
