'use client';

import React from 'react';
import { Product } from '@/types';
import { ProductCard } from './ProductCard';
import { Skeleton } from '@/components/ui/Skeleton';
import { PackageOpen } from 'lucide-react';

interface ProductGridProps {
  products: Product[];
  isLoading?: boolean;
  onAddToCart?: (product: Product) => void;
  emptyTitle?: string;
  emptyDescription?: string;
}

export function ProductGrid({
  products,
  isLoading = false,
  onAddToCart,
  emptyTitle = 'لا توجد منتجات حالياً',
  emptyDescription = 'لم نتمكن من العثور على أي منتجات مطابقة لخياراتك.',
}: ProductGridProps) {
  if (isLoading) {
    return (
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-6">
        {Array.from({ length: 8 }).map((_, index) => (
          <div
            key={index}
            className="flex flex-col gap-3 rounded-2xl border border-white/10 p-4 bg-[#141619]"
          >
            <Skeleton className="aspect-square w-full rounded-xl bg-[#161920]" />
            <Skeleton className="h-4 w-1/3 bg-[#161920]" />
            <Skeleton className="h-6 w-3/4 bg-[#161920]" />
            <Skeleton className="h-4 w-full bg-[#161920]" />
            <div className="mt-4 flex items-center justify-between">
              <Skeleton className="h-6 w-20 bg-[#161920]" />
              <Skeleton className="h-9 w-24 rounded-lg bg-[#161920]" />
            </div>
          </div>
        ))}
      </div>
    );
  }

  if (products.length === 0) {
    return (
      <div className="flex flex-col items-center justify-center rounded-2xl border border-dashed border-white/15 py-16 px-4 text-center bg-[#141619]/50">
        <div className="flex h-16 w-16 items-center justify-center rounded-full bg-[#161920] text-[#C5A059] mb-4 border border-white/5">
          <PackageOpen className="h-8 w-8" aria-hidden="true" />
        </div>
        <h3 className="text-lg font-bold text-white mb-1">{emptyTitle}</h3>
        <p className="text-xs sm:text-sm text-zinc-400 max-w-md">{emptyDescription}</p>
      </div>
    );
  }

  return (
    <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-6">
      {products.map((product) => (
        <ProductCard key={product.productId} product={product} onAddToCart={onAddToCart} />
      ))}
    </div>
  );
}
