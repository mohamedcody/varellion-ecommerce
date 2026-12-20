'use client';

import React, { useState, useEffect, useRef } from 'react';
import { Product } from '@/types';
import { useCart } from '@/context/CartContext';
import { Button } from '@/components/ui/Button';
import {
  ShieldCheck,
  Truck,
  RotateCcw,
  Check,
  ShoppingBag,
  Sparkles,
  Plus,
  Minus,
  CheckCircle2,
} from 'lucide-react';
import Link from 'next/link';
import Image from 'next/image';

export interface ProductDetailClientProps {
  product: Product;
}

export function ProductDetailClient({ product }: ProductDetailClientProps) {
  const initialImage =
    (product as any).primaryImage ||
    product.images?.find((img) => img.isMain)?.imageUrl ||
    product.images?.[0]?.imageUrl ||
    '';

  const [selectedImage, setSelectedImage] = useState<string>(initialImage);
  const [quantity, setQuantity] = useState<number>(1);
  const [isAdded, setIsAdded] = useState<boolean>(false);
  const [showStickyBar, setShowStickyBar] = useState<boolean>(false);
  const actionButtonRef = useRef<HTMLDivElement>(null);
  const addedTimeoutRef = useRef<NodeJS.Timeout | null>(null);

  const { addItem, openCart } = useCart();

  useEffect(() => {
    return () => {
      if (addedTimeoutRef.current) {
        clearTimeout(addedTimeoutRef.current);
      }
    };
  }, []);

  // Show sticky bottom bar on mobile using IntersectionObserver to eliminate layout thrashing
  useEffect(() => {
    const target = actionButtonRef.current;
    if (!target || typeof IntersectionObserver === 'undefined') return;

    const observer = new IntersectionObserver(
      ([entry]) => {
        setShowStickyBar(!entry.isIntersecting && entry.boundingClientRect.top < 0);
      },
      { threshold: 0 }
    );

    observer.observe(target);
    return () => observer.disconnect();
  }, []);

  const handleAddToCart = () => {
    if (!product || product.availableStock <= 0) return;
    addItem(product, quantity);
    setIsAdded(true);
    if (addedTimeoutRef.current) {
      clearTimeout(addedTimeoutRef.current);
    }
    addedTimeoutRef.current = setTimeout(() => setIsAdded(false), 2200);
  };

  const handleFastBuy = () => {
    if (!product || product.availableStock <= 0) return;
    addItem(product, quantity);
    openCart();
  };

  const handleIncrement = () => {
    setQuantity((prev) => Math.min(product.availableStock || 99, prev + 1));
  };

  const handleDecrement = () => {
    setQuantity((prev) => Math.max(1, prev - 1));
  };

  const hasSpecifications = Boolean(product.specifications && product.specifications.length > 0);

  return (
    <div className="space-y-12" dir="rtl">
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-10 lg:gap-14 items-start">
        {/* Left / Gallery Column */}
        <div className="flex flex-col gap-4">
          {/* Main Visual Display */}
          <div className="relative aspect-square w-full overflow-hidden rounded-2xl border border-white/10 bg-[#141619] shadow-md group">
            {selectedImage ? (
              <Image
                src={selectedImage}
                alt={product.nameAr}
                fill
                sizes="(max-width: 1024px) 100vw, 50vw"
                priority
                className="object-cover object-center transition-transform duration-500 ease-[cubic-bezier(0.22,1,0.36,1)] group-hover:scale-105"
              />
            ) : (
              <div className="flex h-full w-full items-center justify-center text-zinc-400 text-xs">
                لا توجد صورة
              </div>
            )}

            {/* Top Badges */}
            <div className="absolute top-4 right-4 z-10 flex flex-col gap-2">
              <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-semibold bg-[#0E0F11]/85 text-[#C5A059] border border-[#C5A059]/30 backdrop-blur-md">
                <CheckCircle2 className="w-3.5 h-3.5 text-[#C5A059]" />
                <span>معاينة وفحص قبل الدفع</span>
              </span>
            </div>

            {/* Out of Stock Overlay */}
            {product.availableStock <= 0 && (
              <div className="absolute inset-0 bg-[#0E0F11]/80 backdrop-blur-xs flex items-center justify-center z-20">
                <span className="px-4 py-2 rounded-xl bg-rose-500/20 text-rose-300 border border-rose-500/30 font-bold text-sm">
                  نفد من المخزون حالياً
                </span>
              </div>
            )}
          </div>

          {/* Thumbnails list if multiple */}
          {product.images && product.images.length > 1 && (
            <div className="flex items-center gap-3 overflow-x-auto pb-2 scrollbar-none" role="group" aria-label="صور المنتج الإضافية">
              {product.images.map((img, idx) => (
                <button
                  key={img.imageId || idx}
                  type="button"
                  onClick={() => setSelectedImage(img.imageUrl)}
                  className={`relative h-20 w-20 shrink-0 overflow-hidden rounded-xl border-2 transition-all cursor-pointer ${
                    selectedImage === img.imageUrl
                      ? 'border-[#C5A059] ring-2 ring-[#C5A059]/30'
                      : 'border-white/10 opacity-60 hover:opacity-100 hover:border-white/20'
                  }`}
                  aria-label={`عرض صورة رقم ${idx + 1} من ${product.images.length}`}
                  aria-pressed={selectedImage === img.imageUrl}
                >
                  <Image src={img.imageUrl} alt="" aria-hidden="true" fill sizes="80px" loading="lazy" className="object-cover" />
                </button>
              ))}
            </div>
          )}
        </div>

        {/* Right / Product Information & Purchase Column */}
        <div className="flex flex-col gap-6">
          {/* SKU & Category */}
          <div className="flex items-center justify-between text-xs text-zinc-400">
            <span className="font-mono">كود الموديل: {product.sku}</span>
            <span className="font-semibold text-[#C5A059] tracking-wide">
              {product.category?.nameAr || 'منتج أصلي'}
            </span>
          </div>

          {/* Product Title & English Subtitle */}
          <div>
            <h1 className="text-2xl sm:text-3xl lg:text-4xl font-bold text-white tracking-tight leading-tight text-balance">
              {product.nameAr}
            </h1>
            {product.nameEn && (
              <p lang="en" className="font-mono text-xs font-semibold tracking-widest uppercase text-zinc-400 mt-1">
                {product.nameEn}
              </p>
            )}
          </div>

          {/* Price Box */}
          <div className="flex items-baseline justify-between p-4 rounded-xl bg-[#141619] border border-white/10 shadow-xs">
            <div className="flex items-baseline gap-2">
              <span className="text-3xl font-bold text-[#C5A059] tabular-nums">
                {product.price.toLocaleString('ar-EG')}
              </span>
              <span className="text-sm font-bold text-zinc-300">ج.م</span>
            </div>

            <div className="text-xs font-medium text-emerald-400 flex items-center gap-1">
              <CheckCircle2 className="w-3.5 h-3.5" />
              <span>شامل المعاينة مع المندوب</span>
            </div>
          </div>

          {/* Arabic Description */}
          <div className="space-y-2">
            <h2 className="font-bold text-xs text-zinc-300 uppercase tracking-wider">تفاصيل القطعة:</h2>
            <div className="text-xs sm:text-sm text-zinc-300 leading-relaxed bg-[#141619] p-4 rounded-xl border border-white/10">
              <p>{product.descriptionAr}</p>
            </div>
          </div>

          {/* Stock Indicator */}
          <div className="flex items-center gap-2 text-xs font-semibold">
            {product.availableStock > 0 ? (
              <div className="inline-flex items-center gap-2 text-emerald-400 bg-emerald-500/10 px-3 py-1 rounded-lg border border-emerald-500/20">
                <span className="h-2 w-2 rounded-full bg-emerald-400 animate-pulse" />
                <span>
                  متوفر في المخزون
                  {product.availableStock <= 5 ? ` (متبقي ${product.availableStock} قطع فقط)` : ' — جاهز للشحن الفوري للمحافظات'}
                </span>
              </div>
            ) : (
              <span className="text-rose-400 font-bold bg-rose-500/10 px-3 py-1 rounded-lg border border-rose-500/20">
                غير متوفر حالياً
              </span>
            )}
          </div>

          {/* Quantity Selector & Primary Action Buttons */}
          <div ref={actionButtonRef} className="flex flex-col gap-3 pt-2">
            {product.availableStock > 0 && (
              <div className="flex items-center gap-3">
                <span className="text-xs font-semibold text-zinc-300">الكمية:</span>
                <div className="flex items-center border border-white/10 rounded-lg bg-[#141619]">
                  <button
                    type="button"
                    onClick={handleDecrement}
                    disabled={quantity <= 1}
                    className="p-2 text-zinc-400 hover:text-white disabled:opacity-40 transition-colors cursor-pointer"
                    aria-label="تقليل الكمية"
                  >
                    <Minus className="h-4 w-4" />
                  </button>
                  <span className="px-3 text-sm font-bold tabular-nums text-white">{quantity}</span>
                  <button
                    type="button"
                    onClick={handleIncrement}
                    disabled={quantity >= product.availableStock}
                    className="p-2 text-zinc-400 hover:text-white disabled:opacity-40 transition-colors cursor-pointer"
                    aria-label="زيادة الكمية"
                  >
                    <Plus className="h-4 w-4" />
                  </button>
                </div>
              </div>
            )}

            <div className="flex flex-col sm:flex-row gap-3">
              <Button
                onClick={handleAddToCart}
                disabled={product.availableStock <= 0}
                variant="luxury"
                size="lg"
                className="flex-1 gap-2.5 font-bold shadow-xs min-h-[48px] bg-[#C5A059] text-[#0E0F11] hover:bg-[#D4BC9A]"
              >
                {isAdded ? (
                  <>
                    <Check className="h-5 w-5 text-[#0E0F11]" aria-hidden="true" />
                    <span>تمت الإضافة إلى السلة ✓</span>
                  </>
                ) : (
                  <>
                    <ShoppingBag className="h-5 w-5" aria-hidden="true" />
                    <span>أضف إلى سلة المشتريات</span>
                  </>
                )}
              </Button>

              <Button
                onClick={handleFastBuy}
                disabled={product.availableStock <= 0}
                variant="outline"
                size="lg"
                className="sm:w-auto gap-2 font-bold min-h-[48px] border-white/15 bg-white/5 text-white hover:bg-white/10"
              >
                <span>عرض السلة ومراجعة الطلب</span>
              </Button>
            </div>
          </div>

          {/* Inspection and Guarantee Banner */}
          <div className="rounded-2xl border border-white/10 bg-[#141619] p-5 space-y-3 shadow-xs">
            <div className="flex items-start gap-3">
              <ShieldCheck className="h-5 w-5 text-[#C5A059] shrink-0 mt-0.5" aria-hidden="true" />
              <div className="text-xs">
                <strong className="text-white block font-bold mb-0.5">
                  معاينة وفحص قبل الاستلام
                </strong>
                <span className="text-zinc-400 leading-relaxed">
                  يحق لك فتح الشحنة وفحص جودة القطعة والتأكد من مطابقتها التامة أمام المندوب قبل دفع أي مبلغ.
                </span>
              </div>
            </div>

            <div className="flex items-start gap-3 pt-2 border-t border-white/5">
              <Truck className="h-5 w-5 text-[#C5A059] shrink-0 mt-0.5" aria-hidden="true" />
              <div className="text-xs">
                <strong className="text-white block font-bold mb-0.5">
                  توصيل سريع لكافة الـ 27 محافظة مصرية
                </strong>
                <span className="text-zinc-400 leading-relaxed">
                  شحن مؤمن خلال 24 إلى 72 ساعة مع خيار الدفع عند الاستلام نقداً (Cash on Delivery).
                </span>
              </div>
            </div>

            <div className="flex items-start gap-3 pt-2 border-t border-white/5">
              <RotateCcw className="h-5 w-5 text-[#C5A059] shrink-0 mt-0.5" aria-hidden="true" />
              <div className="text-xs">
                <strong className="text-white block font-bold mb-0.5">
                  ضمان استبدال واسترجاع 14 يوماً
                </strong>
                <span className="text-zinc-400 leading-relaxed">
                  سياسة إرجاع واستبدال سهلة وفقاً للائحة جهاز حماية المستهلك المصري.
                </span>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Data-Driven Product Specifications Table */}
      <div className="space-y-4 pt-6 border-t border-white/10">
        <div className="flex items-center gap-2">
          <Sparkles className="h-4 w-4 text-[#C5A059]" aria-hidden="true" />
          <h2 className="font-bold text-base text-white">المواصفات الفنية والحرفية المعتمدة:</h2>
        </div>

        <div className="rounded-2xl border border-white/10 bg-[#141619] overflow-hidden text-xs sm:text-sm shadow-xs">
          <table className="w-full text-start border-collapse">
            <thead className="bg-[#161920] border-b border-white/10 font-semibold text-zinc-400">
              <tr>
                <th scope="col" className="p-3.5 text-start font-semibold">المعيار / الخاصية</th>
                <th scope="col" className="p-3.5 text-start font-semibold border-r border-white/10">التفاصيل والمواصفات</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/5 text-zinc-200">
              {hasSpecifications ? (
                product.specifications!.map((spec, index) => (
                  <tr key={`${spec.labelEn || spec.labelAr}-${index}`} className="hover:bg-white/[0.02] transition-colors">
                    <th scope="row" className="p-3.5 text-zinc-400 font-medium text-start">
                      {spec.labelAr}
                    </th>
                    <td className="p-3.5 font-bold text-white border-r border-white/10">
                      {spec.valueAr}
                    </td>
                  </tr>
                ))
              ) : (
                <>
                  <tr className="hover:bg-white/[0.02] transition-colors">
                    <th scope="row" className="p-3.5 text-zinc-400 font-medium text-start">
                      كود الموديل (SKU)
                    </th>
                    <td className="p-3.5 font-bold text-white border-r border-white/10 font-mono">
                      {product.sku}
                    </td>
                  </tr>
                  {product.category?.nameAr && (
                    <tr className="hover:bg-white/[0.02] transition-colors">
                      <th scope="row" className="p-3.5 text-zinc-400 font-medium text-start">
                        الفئة
                      </th>
                      <td className="p-3.5 font-bold text-white border-r border-white/10">
                        {product.category.nameAr}
                      </td>
                    </tr>
                  )}
                  <tr className="hover:bg-white/[0.02] transition-colors">
                    <th scope="row" className="p-3.5 text-zinc-400 font-medium text-start">
                      الضمان والفحص
                    </th>
                    <td className="p-3.5 font-bold text-white border-r border-white/10">
                      فحص جودة ومطابقة قبل الشحن مع معاينة كاملة عند الاستلام
                    </td>
                  </tr>
                </>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Sticky Bottom Buy Bar on Mobile (hidden when product is out of stock to preserve screen real estate) */}
      <div
        aria-hidden={!(showStickyBar && (product.availableStock ?? 0) > 0)}
        className={`fixed bottom-0 inset-x-0 z-40 lg:hidden bg-[#0E0F11]/95 backdrop-blur-md border-t border-white/10 p-3.5 shadow-2xl transition-transform duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] ${
          showStickyBar && (product.availableStock ?? 0) > 0 ? 'translate-y-0 visible' : 'translate-y-full pointer-events-none invisible'
        }`}
      >
        <div className="flex items-center justify-between gap-3 max-w-md mx-auto">
          <div className="flex items-center gap-2.5 min-w-0">
            {selectedImage && (
              <Image
                src={selectedImage}
                alt=""
                width={44}
                height={44}
                loading="lazy"
                className="w-11 h-11 rounded-lg object-cover border border-white/10 shrink-0"
              />
            )}
            <div className="min-w-0">
              <p className="text-xs font-bold text-white truncate">{product.nameAr}</p>
              <p className="text-xs font-bold text-[#C5A059] tabular-nums mt-0.5">
                {product.price.toLocaleString('ar-EG')} ج.م
              </p>
            </div>
          </div>

          <Button
            onClick={handleAddToCart}
            disabled={product.availableStock <= 0}
            variant="luxury"
            size="sm"
            className="shrink-0 gap-1.5 font-bold bg-[#C5A059] text-[#0E0F11] hover:bg-[#D4BC9A] h-10 px-4 text-xs"
          >
            {isAdded ? (
              <>
                <Check className="h-4 w-4" />
                <span>تم ✓</span>
              </>
            ) : (
              <>
                <ShoppingBag className="h-4 w-4" />
                <span>أضف للسلة</span>
              </>
            )}
          </Button>
        </div>
      </div>
    </div>
  );
}

export default ProductDetailClient;
