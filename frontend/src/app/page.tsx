import Link from 'next/link';
import Image from 'next/image';
import { catalogService } from '@/services/api';
import { Product, Category } from '@/types';
import { cn } from '@/lib/utils';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { ProductCard } from '@/components/product/ProductCard';
import { TaglineReveal } from '@/components/home/TaglineReveal';
import { CraftsmanshipComparison } from '@/components/home/CraftsmanshipComparison';
import { HowItWorks } from '@/components/home/HowItWorks';
import { CustomerReviews } from '@/components/home/CustomerReviews';
import { HomeFaq } from '@/components/home/HomeFaq';
import {
  ShieldCheck,
  Truck,
  RotateCcw,
  Banknote,
  Sparkles,
  ArrowLeft,
  Award,
  CheckCircle2,
} from 'lucide-react';

const FALLBACK_IMAGE =
  'data:image/svg+xml;utf8,<svg xmlns="http://www.w3.org/2000/svg" width="400" height="400" viewBox="0 0 400 400"><rect width="400" height="400" fill="%231a1917"/><text x="50%" y="50%" fill="%23C5A059" font-family="sans-serif" font-size="20" text-anchor="middle" dominant-baseline="middle">VARELLION</text></svg>';

function HeroVisualCard({
  product,
  image,
  aspectRatio = 'aspect-4/5',
  className = '',
  priority = false,
}: {
  product: Product | null;
  image: string;
  aspectRatio?: string;
  className?: string;
  priority?: boolean;
}) {
  const safeImage = image || FALLBACK_IMAGE;
  const isDataUri = safeImage.startsWith('data:');

  return (
    <div
      className={cn(
        'relative w-full overflow-hidden rounded-2xl border border-white/15 bg-obsidian-900 shadow-2xl group transition-all duration-500 ease-[cubic-bezier(0.22,1,0.36,1)] hover:border-gold-500/50',
        aspectRatio,
        className
      )}
    >
      <Image
        src={safeImage}
        alt={product?.nameAr || 'ساعة VARELLION الفاخرة'}
        fill
        sizes="(max-width: 1024px) 100vw, 42vw"
        className="object-cover object-center transition-transform duration-700 ease-[cubic-bezier(0.22,1,0.36,1)] group-hover:scale-105"
        priority={priority}
        fetchPriority={priority ? 'high' : 'auto'}
        unoptimized={isDataUri}
      />

      {/* Dark Luxury Vignette Overlay */}
      <div className="absolute inset-0 bg-gradient-to-t from-obsidian-950/95 via-obsidian-950/40 to-transparent flex flex-col justify-end p-5 sm:p-6 text-white text-start">
        <div className="flex items-center gap-2 mb-2">
          <span className="inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-semibold bg-gold-500/20 text-gold-500 border border-gold-500/30">
            {product?.isFeatured ? 'الإصدار الرائد المميز' : 'الأكثر طلباً ومبيعاً'}
          </span>
          <span className="inline-flex items-center gap-1 text-xs font-mono text-emerald-400 bg-emerald-500/10 px-2 py-0.5 rounded-full">
            <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 animate-pulse" />
            متاح للشحن الفوري
          </span>
        </div>

        <h2 className="text-lg sm:text-xl font-bold text-white tracking-wide">
          {product?.nameAr || 'ساعة فارليون كرونوغراف الملكية'}
        </h2>
        <p className="text-xs text-zinc-300 mt-1 line-clamp-1 leading-relaxed">
          {product?.descriptionAr || 'دقة واحترافية لا تضاهى بتصميم يعكس هيبتك اليومية.'}
        </p>

        <div className="mt-3 flex items-center justify-between pt-3 border-t border-white/10">
          <div className="flex flex-col">
            <span className="text-xs text-zinc-400">السعر شامل المعاينة وفحص القطعة</span>
            <span className="text-lg sm:text-xl font-bold text-gold-500 tabular-nums">
              {product ? product.price.toLocaleString('ar-EG') : '1,850'}{' '}
              <span className="text-xs font-normal text-zinc-300">ج.م</span>
            </span>
          </div>

          <Link
            href={product ? `/products/${product.slug}` : '/products'}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-gold-500 text-obsidian-950 font-bold text-xs hover:bg-[#D4BC9A] hover:text-obsidian-950 transition-colors shadow-sm"
          >
            <span>عاين واطلب القطعة</span>
            <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
          </Link>
        </div>
      </div>
    </div>
  );
}

export default async function HomePage() {
  let bestSellers: Product[] = [];
  let categories: Category[] = [];
  let hasCatalogError = false;

  try {
    const [fetchedBestSellers, fetchedCategories] = await Promise.all([
      catalogService.getBestSellers(4),
      catalogService.getCategories(),
    ]);
    bestSellers = fetchedBestSellers;
    categories = fetchedCategories;
  } catch (err) {
    console.error('[HomePage] Catalog fetch error fallback:', err);
    hasCatalogError = true;
  }

  const flagshipProduct = bestSellers.length > 0 ? bestSellers[0] : null;
  const flagshipImage =
    flagshipProduct?.images?.find((img) => img.isMain)?.imageUrl ||
    flagshipProduct?.images?.[0]?.imageUrl ||
    'https://images.unsplash.com/photo-1522335789203-aabd1fc54bc9?auto=format&fit=crop&w=1000&q=85';

  return (
    <div className="flex flex-col items-center bg-obsidian-950 text-ivory-50">
      {/* 1. Hero Section — Asymmetric Luxury Editorial */}
      <section className="relative w-full overflow-hidden border-b border-white/10 bg-obsidian-950 py-8 sm:py-16 lg:py-24 px-4 sm:px-6 lg:px-8">
        <div className="container mx-auto max-w-7xl">
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-14 items-center">
            {/* Right Column (in RTL): Brand Story & Conversion CTAs */}
            <div className="lg:col-span-7 space-y-4 sm:space-y-6 text-start">
              {/* Brand Eyebrow Badge */}
              <div className="inline-flex items-center gap-2 rounded-full border border-gold-500/30 bg-gold-500/10 px-3 py-1 text-xs font-semibold text-gold-500 shadow-2xs">
                <Sparkles className="h-3.5 w-3.5 text-gold-500" aria-hidden="true" />
                <span className="tracking-wide">VARELLION — أناقة التفاصيل وحضور متفرد</span>
              </div>

              {/* Main Headline with dark theme approved text gradient */}
              <h1 className="text-2xl sm:text-3xl md:text-4xl lg:text-[2.75rem] xl:text-6xl font-bold tracking-tight text-balance max-w-[680px] leading-[1.2] bg-gradient-to-l from-white via-zinc-100 to-zinc-400 bg-clip-text text-transparent">
                ساعات فاخرة ومحافظ جلد طبيعي وإكسسوارات رجالية بأعلى جودة في مصر
              </h1>

              {/* Value Description */}
              <p className="max-w-[680px] text-xs sm:text-base text-zinc-300 leading-relaxed text-pretty">
                نختار لك بعناية أرقى الموديلات بأعلى معايير التشطيب والخامات. اطلب قطعتك وافحصها بالكامل مع مندوب الشحن قبل الدفع، مع توصيل سريع لجميع محافظات مصر.
              </p>

              {/* Mobile-Only Showcase Card (FIND-02) */}
              <div className="block lg:hidden my-2">
                <HeroVisualCard
                  product={flagshipProduct}
                  image={flagshipImage}
                  aspectRatio="aspect-16/10 sm:aspect-16/9"
                />
              </div>

              {/* Action CTAs */}
              <div className="flex flex-wrap items-center gap-3 pt-1 sm:pt-2">
                <Link href="/products?category=watches">
                  <Button
                    variant="luxury"
                    size="lg"
                    className="gap-2.5 shadow-sm min-h-[46px] px-5 sm:px-6 text-xs sm:text-sm font-bold bg-gold-500 text-obsidian-950 hover:bg-[#D4BC9A] hover:text-obsidian-950"
                  >
                    <span>استكشف مجموعة الساعات</span>
                    <ArrowLeft className="h-4 w-4" aria-hidden="true" />
                  </Button>
                </Link>
                <Link href="/products?category=leather-goods">
                  <Button
                    variant="outline"
                    size="lg"
                    className="gap-2 min-h-[46px] px-5 sm:px-6 text-xs sm:text-sm font-semibold border-white/15 bg-white/5 text-white hover:bg-white/10 hover:border-white/25"
                  >
                    <span>محافظ وحاملات البطاقات</span>
                    <ArrowLeft className="h-4 w-4 text-zinc-400" aria-hidden="true" />
                  </Button>
                </Link>
              </div>

              {/* Trust Indicators Strip */}
              <div className="pt-4 flex flex-wrap items-center gap-4 text-xs font-medium text-zinc-300 border-t border-white/10">
                <span className="flex items-center gap-1.5 text-white">
                  <CheckCircle2 className="h-4 w-4 text-gold-500" aria-hidden="true" />
                  <span>معاينة وفحص قبل الدفع</span>
                </span>
                <span className="text-white/20">•</span>
                <span className="flex items-center gap-1.5 text-white">
                  <Truck className="h-4 w-4 text-gold-500" aria-hidden="true" />
                  <span>شحن سريع لـ 27 محافظة</span>
                </span>
                <span className="text-white/20">•</span>
                <span className="flex items-center gap-1.5 text-white">
                  <Banknote className="h-4 w-4 text-gold-500" aria-hidden="true" />
                  <span>الدفع عند الاستلام نقداً</span>
                </span>
              </div>
            </div>

            {/* Desktop Column: Hero Visual Showcase Card */}
            <div className="hidden lg:block lg:col-span-5 relative">
              <HeroVisualCard
                product={flagshipProduct}
                image={flagshipImage}
                aspectRatio="aspect-4/5"
                priority
              />
            </div>
          </div>
        </div>
      </section>

      {/* 2. 4 Egyptian Confidence Drivers Bar */}
      <section
        className="w-full border-b border-white/10 bg-obsidian-900 py-10 px-4 sm:px-6 lg:px-8"
        aria-label="مميزات وثقة الشراء"
      >
        <h2 className="sr-only">مميزات وضمانات الشراء من VARELLION</h2>
        <div className="container mx-auto max-w-7xl grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <div className="p-5 rounded-xl border border-white/10 bg-obsidian-850 hover:border-gold-500/40 transition-colors space-y-2 text-start">
            <div className="flex items-center gap-3">
              <div className="p-2.5 rounded-lg bg-obsidian-950 text-gold-500 border border-gold-500/25 shrink-0">
                <ShieldCheck className="h-5 w-5" aria-hidden="true" />
              </div>
              <h3 className="text-sm font-bold text-white">معاينة وفحص قبل الدفع</h3>
            </div>
            <p className="text-xs text-zinc-400 leading-relaxed pt-1">
              افتح الشحنة وافحص ساعتك ومشترياتك وتأكد من الجودة والخامة بنفسك قبل سداد أي مبلغ للمندوب.
            </p>
          </div>

          <div className="p-5 rounded-xl border border-white/10 bg-obsidian-850 hover:border-gold-500/40 transition-colors space-y-2 text-start">
            <div className="flex items-center gap-3">
              <div className="p-2.5 rounded-lg bg-obsidian-950 text-gold-500 border border-gold-500/25 shrink-0">
                <Banknote className="h-5 w-5" aria-hidden="true" />
              </div>
              <h3 className="text-sm font-bold text-white">الدفع عند الاستلام</h3>
            </div>
            <p className="text-xs text-zinc-400 leading-relaxed pt-1">
              خدمة الدفع نقداً متاحة لكافة الطلبات في 27 محافظة بدون الحاجة لبطاقة بنكية مسبقة.
            </p>
          </div>

          <div className="p-5 rounded-xl border border-white/10 bg-obsidian-850 hover:border-gold-500/40 transition-colors space-y-2 text-start">
            <div className="flex items-center gap-3">
              <div className="p-2.5 rounded-lg bg-obsidian-950 text-gold-500 border border-gold-500/25 shrink-0">
                <RotateCcw className="h-5 w-5" aria-hidden="true" />
              </div>
              <h3 className="text-sm font-bold text-white">ضمان استبدال 14 يوماً</h3>
            </div>
            <p className="text-xs text-zinc-400 leading-relaxed pt-1">
              حق كامل ومكفول لاستبدال أو إرجاع المنتج بسهولة وفقاً للائحة جهاز حماية المستهلك المصري.
            </p>
          </div>

          <div className="p-5 rounded-xl border border-white/10 bg-obsidian-850 hover:border-gold-500/40 transition-colors space-y-2 text-start">
            <div className="flex items-center gap-3">
              <div className="p-2.5 rounded-lg bg-obsidian-950 text-gold-500 border border-gold-500/25 shrink-0">
                <Truck className="h-5 w-5" aria-hidden="true" />
              </div>
              <h3 className="text-sm font-bold text-white">تغطية 27 محافظة مصرية</h3>
            </div>
            <p className="text-xs text-zinc-400 leading-relaxed pt-1">
              شحن سريع ومؤمن لباب بيتك أينما كنت في القاهرة، الجيزة، الإسكندرية، الدلتا أو الصعيد.
            </p>
          </div>
        </div>
      </section>

      {/* 3. Mandatory B11 Tagline Reveal Section */}
      <TaglineReveal />

      {/* 4. Craftsmanship & Market Comparison */}
      <CraftsmanshipComparison />

      {/* 5. Best Sellers Section */}
      <section className="w-full py-16 sm:py-24 px-4 sm:px-6 lg:px-8 border-b border-white/10 bg-obsidian-950">
        <div className="container mx-auto max-w-7xl space-y-8">
          <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4 text-start">
            <div>
              <div className="inline-flex items-center gap-1.5 text-xs font-bold text-gold-500 mb-1">
                <Award className="h-3.5 w-3.5 text-gold-500" aria-hidden="true" />
                <span>الخيارات الأكثر طلباً في مصر</span>
              </div>
              <h2 className="text-xl sm:text-2xl lg:text-3xl xl:text-4xl font-bold text-white tracking-tight">
                الأكثر طلباً ومبيعاً
              </h2>
            </div>
            <Link
              href="/products"
              className="text-xs font-bold text-gold-500 hover:underline flex items-center gap-1 transition-colors"
            >
              <span>تصفح كل التشكيلة الفاخرة</span>
              <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
            </Link>
          </div>

          {/* Grid of Best Sellers */}
          {hasCatalogError ? (
            <div className="flex flex-col items-center justify-center p-8 rounded-xl border border-white/10 bg-obsidian-900 text-center my-4">
              <p className="text-sm text-zinc-400 mb-3">
                جارٍ تحديث معروضات الكتالوج. يمكنك استعراض كافة القطع المتاحة مباشرة.
              </p>
              <Link href="/products">
                <Button variant="luxury" size="sm" className="bg-gold-500 text-obsidian-950">
                  الانتقال إلى الكتالوج الفاخر
                </Button>
              </Link>
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-6">
              {bestSellers.map((product) => (
                <ProductCard key={product.productId} product={product} />
              ))}
            </div>
          )}
        </div>
      </section>

      {/* 6. Curated Category Visual Cards */}
      <section className="w-full py-16 sm:py-24 px-4 sm:px-6 lg:px-8 bg-obsidian-900 border-b border-white/10">
        <div className="container mx-auto max-w-7xl space-y-8">
          <div className="text-center max-w-2xl mx-auto space-y-2">
            <h2 className="text-xl sm:text-2xl lg:text-3xl xl:text-4xl font-bold text-white tracking-tight">
              استكشف مجموعاتنا المميزة
            </h2>
            <p className="text-xs sm:text-sm text-zinc-400 leading-relaxed">
              تشكيلة منتقاة بعناية فائقة لتلبي ذوق الرجل العصري الباحث عن الشياكة والعملية بأفضل قيمة وسعر.
            </p>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
            {categories.map((cat) => {
              const categoryCover =
                cat.slug === 'watches'
                  ? 'https://images.unsplash.com/photo-1524805444758-089113d48a6d?auto=format&fit=crop&w=800&q=80'
                  : cat.slug === 'leather-goods'
                    ? 'https://images.unsplash.com/photo-1627123424574-724758594e93?auto=format&fit=crop&w=800&q=80'
                    : 'https://images.unsplash.com/photo-1611591475883-c5a58fb89bfd?auto=format&fit=crop&w=800&q=80';

              return (
                <Link
                  key={cat.categoryId}
                  href={`/products?category=${cat.slug}`}
                  className="group relative flex flex-col justify-end overflow-hidden rounded-2xl border border-white/10 bg-obsidian-950 p-6 min-h-[300px] shadow-sm hover:border-[#C5A059]/60 transition-all duration-500 ease-[cubic-bezier(0.22,1,0.36,1)] text-start"
                >
                  <Image
                    src={categoryCover || FALLBACK_IMAGE}
                    alt={cat.nameAr}
                    fill
                    sizes="(max-width: 768px) 100vw, (max-width: 1200px) 50vw, 33vw"
                    loading="lazy"
                    unoptimized={(categoryCover || FALLBACK_IMAGE).startsWith('data:')}
                    className="object-cover object-center transition-transform duration-700 ease-[cubic-bezier(0.22,1,0.36,1)] group-hover:scale-105 opacity-60 group-hover:opacity-75"
                  />

                  {/* Dark Obsidian Vignette */}
                  <div className="absolute inset-0 bg-gradient-to-t from-[#0E0F11] via-[#0E0F11]/60 to-transparent" />

                  {/* Content Overlay */}
                  <div className="relative z-10 text-white space-y-2">
                    <span className="inline-block px-2.5 py-0.5 rounded-full text-[11px] font-semibold bg-gold-500/20 text-gold-500 border border-gold-500/30">
                      {cat.productCount ? `${cat.productCount} معروضات متوفرة` : 'تشكيلة حصرية'}
                    </span>
                    <h3 className="text-xl font-bold text-white group-hover:text-gold-500 transition-colors">
                      {cat.nameAr}
                    </h3>
                    <p className="text-xs text-zinc-300 line-clamp-2 leading-relaxed">
                      {cat.descriptionAr}
                    </p>
                    <div className="pt-2 flex items-center gap-1.5 text-xs font-bold text-gold-500">
                      <span>استكشف التشكيلة</span>
                      <ArrowLeft className="h-3.5 w-3.5 transition-transform group-hover:-translate-x-1" aria-hidden="true" />
                    </div>
                  </div>
                </Link>
              );
            })}
          </div>
        </div>
      </section>

      {/* 7. How It Works Section */}
      <HowItWorks />

      {/* 8. Customer Reviews & Social Proof */}
      <CustomerReviews />

      {/* 9. Objection-Handling FAQ */}
      <HomeFaq />

      {/* 10. Final Luxury CTA Banner */}
      <section className="w-full py-16 sm:py-24 px-4 sm:px-6 lg:px-8 bg-obsidian-950">
        <div className="container mx-auto max-w-5xl rounded-3xl border border-white/15 bg-obsidian-900 p-8 sm:p-14 text-center space-y-6 relative overflow-hidden shadow-2xl">
          <div className="space-y-3 max-w-2xl mx-auto">
            <span className="inline-flex items-center gap-2 rounded-full border border-gold-500/30 bg-gold-500/10 px-3.5 py-1 text-xs font-semibold text-gold-500">
              <Sparkles className="w-3.5 h-3.5" />
              <span>ابدأ تجربتك اليوم بدون أي تردد</span>
            </span>

            <h2 className="text-xl sm:text-2xl lg:text-3xl xl:text-4xl font-bold text-white tracking-tight text-balance leading-snug">
              جاهز لترقية مظهرك اليوم؟ اطلب قطعتك الآن وعاينها بنفسك قبل الدفع
            </h2>

            <p className="text-xs sm:text-sm text-zinc-300 leading-relaxed text-pretty">
              شحن سريع لـ 27 محافظة في مصر، فحص كامل بحضور المندوب، وضمان استبدال واسترجاع 14 يوماً.
            </p>
          </div>

          <div className="flex flex-wrap items-center justify-center gap-3 pt-2">
            <Link href="/products">
              <Button
                variant="luxury"
                size="lg"
                className="gap-2 px-8 min-h-[48px] text-sm font-bold bg-gold-500 text-obsidian-950 hover:bg-[#D4BC9A] hover:text-obsidian-950 shadow-md"
              >
                <span>تسوق التشكيلة الفاخرة الآن</span>
                <ArrowLeft className="w-4 h-4" />
              </Button>
            </Link>
          </div>

          {/* Guarantee Pills */}
          <div className="pt-4 flex flex-wrap items-center justify-center gap-6 text-xs text-zinc-400 border-t border-white/5">
            <span className="flex items-center gap-1.5">
              <CheckCircle2 className="w-4 h-4 text-emerald-400" />
              <span>معاينة مجانية قبل الدفع</span>
            </span>
            <span className="text-white/20">•</span>
            <span className="flex items-center gap-1.5">
              <CheckCircle2 className="w-4 h-4 text-emerald-400" />
              <span>الدفع عند الاستلام (COD)</span>
            </span>
            <span className="text-white/20">•</span>
            <span className="flex items-center gap-1.5">
              <CheckCircle2 className="w-4 h-4 text-emerald-400" />
              <span>ضمان استبدال واسترجاع 14 يوماً</span>
            </span>
          </div>
        </div>
      </section>
    </div>
  );
}
