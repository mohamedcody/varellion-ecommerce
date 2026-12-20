'use client';

import React, { useState, useEffect, useRef } from 'react';
import Link from 'next/link';
import Image from 'next/image';
import { Product } from '@/types';
import { Badge } from '@/components/ui/Badge';
import { Button } from '@/components/ui/Button';
import { useCart } from '@/context/CartContext';
import { ShoppingBag, Check } from 'lucide-react';
import { cn } from '@/lib/utils';

const FALLBACK_IMAGE =
  'data:image/svg+xml;utf8,<svg xmlns="http://www.w3.org/2000/svg" width="400" height="400" viewBox="0 0 400 400"><rect width="400" height="400" fill="%231a1917"/><text x="50%" y="50%" fill="%23C5A059" font-family="sans-serif" font-size="20" text-anchor="middle" dominant-baseline="middle">VARELLION</text></svg>';

interface ProductCardProps {
  product: Product;
  onAddToCart?: (product: Product) => void;
}

export function ProductCard({ product, onAddToCart }: ProductCardProps) {
  const [isAdded, setIsAdded] = useState(false);
  const [activeImageIndex, setActiveImageIndex] = useState(0);
  const [failedImages, setFailedImages] = useState<Record<number, boolean>>({});
  const [touchStartX, setTouchStartX] = useState<number | null>(null);
  const { addItem } = useCart();
  const addedTimeoutRef = useRef<NodeJS.Timeout | null>(null);

  useEffect(() => {
    return () => {
      if (addedTimeoutRef.current) {
        clearTimeout(addedTimeoutRef.current);
      }
    };
  }, []);

  const availableImages = product.images?.filter((img) => Boolean(img?.imageUrl)) || [];
  const hasMultipleImages = availableImages.length > 1;

  const handleTouchStart = (e: React.TouchEvent) => {
    setTouchStartX(e.touches[0].clientX);
  };

  const handleTouchEnd = (e: React.TouchEvent) => {
    if (touchStartX === null || !hasMultipleImages) return;
    const touchEndX = e.changedTouches[0].clientX;
    const diff = touchStartX - touchEndX;

    // Minimum swipe threshold (40px)
    if (Math.abs(diff) > 40) {
      if (diff > 0) {
        // Swipe forward (in RTL, swiping left is next image)
        setActiveImageIndex((prev) => (prev + 1) % availableImages.length);
      } else {
        // Swipe backward
        setActiveImageIndex((prev) => (prev - 1 + availableImages.length) % availableImages.length);
      }
    }
    setTouchStartX(null);
  };

  const handleAddToCart = (e: React.MouseEvent) => {
    e.preventDefault();
    e.stopPropagation();

    if (product.availableStock <= 0) return;

    addItem(product, 1);
    setIsAdded(true);
    if (onAddToCart) {
      onAddToCart(product);
    }
    if (addedTimeoutRef.current) {
      clearTimeout(addedTimeoutRef.current);
    }
    addedTimeoutRef.current = setTimeout(() => setIsAdded(false), 2200);
  };

  return (
    <div className="group relative flex flex-col justify-between overflow-hidden rounded-2xl border border-white/10 bg-obsidian-900 shadow-lg transition-all duration-500 ease-[cubic-bezier(0.22,1,0.36,1)] hover:border-gold-500/60 hover:shadow-2xl hover:-translate-y-1 text-start">
      {/* Product Image Frame with Dual-Image Luxury Crossfade & Mobile Gestures */}
      <div
        className="relative aspect-square sm:aspect-4/5 w-full overflow-hidden bg-obsidian-950 select-none rounded-t-2xl"
        onTouchStart={handleTouchStart}
        onTouchEnd={handleTouchEnd}
      >
        {/* Clickable Image Layer Linking to Product Details */}
        <Link
          href={`/products/${product.slug}`}
          className="absolute inset-0 z-0 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500 focus-visible:ring-offset-2"
          aria-label={`عرض تفاصيل ${product.nameAr}`}
        >
          {availableImages.length > 0 ? (
            availableImages.map((img, idx) => {
              const isCurrent = activeImageIndex === idx;
              const isSecondaryHover = activeImageIndex === 0 && idx === 1;

              const imgSrc = failedImages[idx] ? FALLBACK_IMAGE : img.imageUrl;
              const isDataUri = imgSrc.startsWith('data:');

              return (
                <Image
                  key={img.imageId || idx}
                  src={imgSrc}
                  alt={img.altAr || product.nameAr}
                  fill
                  sizes="(max-width: 640px) 100vw, (max-width: 1024px) 50vw, 25vw"
                  loading="lazy"
                  unoptimized={isDataUri}
                  onError={() => {
                    setFailedImages((prev) => (prev[idx] ? prev : { ...prev, [idx]: true }));
                  }}
                  className={cn(
                    'object-cover object-center transition-[opacity,transform] duration-500 ease-[cubic-bezier(0.22,1,0.36,1)]',
                    isCurrent
                      ? 'opacity-100 z-1 scale-100 group-hover:scale-105'
                      : isSecondaryHover
                      ? 'opacity-0 group-hover:opacity-100 z-2 group-hover:scale-105'
                      : 'opacity-0 z-0'
                  )}
                />
              );
            })
          ) : (
            <div className="flex h-full w-full items-center justify-center bg-obsidian-950 text-zinc-400 text-xs">
              لا توجد صورة
            </div>
          )}
        </Link>

        {/* Subtle Vignette Gradient for Depth */}
        <div className="absolute inset-0 bg-gradient-to-t from-[#141619] via-transparent to-black/20 pointer-events-none z-1" />

        {/* Mobile Dot Indicators for Multi-Image Preview */}
        {hasMultipleImages && (
          <div
            className="absolute bottom-2 inset-x-0 flex items-center justify-center gap-1 z-10 pointer-events-auto"
            onClick={(e) => {
              e.preventDefault();
              e.stopPropagation();
            }}
          >
            {availableImages.map((_, idx) => (
              <button
                key={idx}
                type="button"
                onClick={(e) => {
                  e.preventDefault();
                  e.stopPropagation();
                  setActiveImageIndex(idx);
                }}
                className="flex min-h-[24px] min-w-[24px] items-center justify-center rounded-full cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500 p-0"
                aria-label={`عرض صورة ${idx + 1} من ${availableImages.length} لـ ${product.nameAr}`}
                aria-current={activeImageIndex === idx}
              >
                <span
                  aria-hidden="true"
                  className={cn(
                    'block h-1.5 rounded-full transition-all duration-300 shadow-xs',
                    activeImageIndex === idx
                      ? 'w-4 bg-[#C5A059]'
                      : 'w-1.5 bg-white/60 hover:bg-white'
                  )}
                />
              </button>
            ))}
          </div>
        )}

        {/* Stock & Trust Badges Overlay */}
        <div className="absolute top-3 right-3 flex flex-col gap-1.5 z-10 pointer-events-none">
          {product.availableStock <= 0 ? (
            <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-xs font-bold bg-rose-500/20 text-rose-300 border border-rose-500/30 backdrop-blur-md shadow-xs">
              نفد من المخزون
            </span>
          ) : product.availableStock <= 5 ? (
            <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-xs font-bold bg-amber-500/20 text-amber-300 border border-amber-500/30 backdrop-blur-md shadow-xs">
              متبقي {product.availableStock} قطع فقط
            </span>
          ) : (
            <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-semibold bg-obsidian-950/80 text-gold-500 border border-[#C5A059]/30 backdrop-blur-md shadow-xs">
              <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 animate-pulse" />
              <span>جاهز للشحن</span>
            </span>
          )}
        </div>
      </div>

      {/* Clickable Content Section */}
      <Link
        href={`/products/${product.slug}`}
        className="p-4 sm:p-5 flex flex-col flex-1 gap-2.5 text-start focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500 focus-visible:ring-offset-2"
        aria-label={`تفاصيل ${product.nameAr}`}
      >
        {/* Category & SKU */}
        <div className="flex items-center justify-between text-xs">
          <span className="font-semibold text-gold-500 tracking-wide text-xs">
            {product.category?.nameAr || 'منتج أصلي'}
          </span>
          <span className="font-mono text-xs text-zinc-400 bg-white/5 px-2 py-0.5 rounded border border-white/5">
            {product.sku}
          </span>
        </div>

        {/* Product Title */}
        <h3 className="font-bold text-base text-white leading-snug line-clamp-2 group-hover:text-gold-500 transition-colors">
          {product.nameAr}
        </h3>

        {/* Short Description */}
        <p className="text-xs text-zinc-300 line-clamp-2 leading-relaxed">
          {product.descriptionAr}
        </p>

        {/* Price Block */}
        <div className="mt-auto pt-3.5 flex items-baseline justify-between border-t border-white/10">
          <div className="flex items-baseline gap-1.5">
            <span className="text-xl sm:text-2xl font-bold text-white tabular-nums tracking-tight">
              {product.price.toLocaleString('ar-EG')}
            </span>
            <span className="text-xs font-semibold text-gold-500">ج.م</span>
          </div>

          {product.availableStock > 0 ? (
            <span className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-400 bg-emerald-500/10 px-2.5 py-0.5 rounded-full border border-emerald-500/20">
              <span className="h-1.5 w-1.5 rounded-full bg-emerald-400 animate-pulse" />
              <span>معاينة قبل الدفع</span>
            </span>
          ) : (
            <span className="text-xs font-bold text-rose-400 bg-rose-500/10 px-2.5 py-0.5 rounded-full border border-rose-500/20">
              غير متوفر
            </span>
          )}
        </div>
      </Link>

      {/* Action Footer (Quick Add to Cart) */}
      <div className="p-4 sm:p-5 pt-0">
        <Button
          onClick={handleAddToCart}
          disabled={product.availableStock <= 0}
          variant={isAdded ? 'secondary' : 'luxury'}
          size="default"
          className={cn(
            'w-full gap-2 min-h-[44px] rounded-xl font-bold text-xs sm:text-sm transition-all shadow-md',
            isAdded
              ? 'bg-emerald-500/20 border border-emerald-500/30 text-emerald-300'
              : product.availableStock <= 0
              ? 'bg-white/5 border border-white/10 text-zinc-400 cursor-not-allowed'
              : 'bg-[#C5A059] hover:bg-[#D4BC9A] text-[#0E0F11] cursor-pointer active:scale-98'
          )}
          aria-label={`إضافة ${product.nameAr} إلى سلة المشتريات`}
        >
          {isAdded ? (
            <>
              <Check className="h-4 w-4 text-emerald-400" aria-hidden="true" />
              <span className="font-bold text-emerald-400">تمت الإضافة للسلة</span>
            </>
          ) : product.availableStock <= 0 ? (
            <span>نفد من المخزون</span>
          ) : (
            <>
              <ShoppingBag className="h-4 w-4 text-[#0E0F11]" aria-hidden="true" />
              <span>أضف للسلة</span>
            </>
          )}
        </Button>
      </div>
    </div>
  );
}
