'use client';

import React, { useState, useEffect, useMemo, Suspense, useCallback } from 'react';
import { useRouter, useSearchParams, usePathname } from 'next/navigation';
import { catalogService } from '@/services/api';
import { Product, Category } from '@/types';
import { ProductGrid } from '@/components/product/ProductGrid';
import { Button } from '@/components/ui/Button';
import { Input } from '@/components/ui/Input';
import { Badge } from '@/components/ui/Badge';
import {
  Search,
  Sparkles,
  X,
  ChevronRight,
  ChevronLeft,
  ArrowUpDown,
  Filter,
  CheckCircle2,
  Watch,
  Wallet,
  Gem,
  RotateCcw,
} from 'lucide-react';
import Link from 'next/link';
import { getBaseSiteUrl } from '@/lib/url';
import { buildBreadcrumbSchema } from '@/lib/seo/schema';
import { JsonLd } from '@/components/seo/JsonLd';

const PAGE_SIZE = 12;

function ProductsContent() {
  const router = useRouter();
  const pathname = usePathname();
  const searchParams = useSearchParams();

  // URL Query Parameters
  const paramCategory = searchParams.get('category') || 'all';
  const paramSearch = searchParams.get('search') || searchParams.get('q') || '';
  const paramSort = (searchParams.get('sort') as any) || 'bestseller';
  const paramFeatured = searchParams.get('featured') === 'true';

  const [products, setProducts] = useState<Product[]>([]);
  const [totalProducts, setTotalProducts] = useState<number>(0);
  const [categories, setCategories] = useState<Category[]>([]);
  const [selectedCategory, setSelectedCategory] = useState<string>(paramCategory);
  const [searchInput, setSearchInput] = useState<string>(paramSearch);
  const [debouncedSearch, setDebouncedSearch] = useState<string>(paramSearch);
  const [sortBy, setSortBy] = useState<'bestseller' | 'price-asc' | 'price-desc' | 'newest'>(paramSort);
  const [isFeaturedOnly, setIsFeaturedOnly] = useState<boolean>(paramFeatured);
  const [inStockOnly, setInStockOnly] = useState<boolean>(false);
  const [currentPage, setCurrentPage] = useState<number>(0);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [fetchError, setFetchError] = useState<string | null>(null);

  // Update URL helper to maintain clean, shareable URLs
  const updateUrl = useCallback((newCategory: string, newSearch: string, newSort: string, newFeatured?: boolean) => {
    const params = new URLSearchParams();

    if (newCategory && newCategory !== 'all') {
      params.set('category', newCategory);
    }
    if (newSearch && newSearch.trim()) {
      params.set('search', newSearch.trim());
    }
    if (newSort && newSort !== 'bestseller') {
      params.set('sort', newSort);
    }
    if (newFeatured) {
      params.set('featured', 'true');
    }

    const queryString = params.toString();
    const targetUrl = queryString ? `${pathname}?${queryString}` : pathname;
    router.push(targetUrl, { scroll: false });
  }, [pathname, router]);

  // Debounce search query input (300ms) and sync with URL query
  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedSearch(searchInput);
      setCurrentPage(0);
      if (searchInput !== paramSearch) {
        updateUrl(selectedCategory, searchInput, sortBy, isFeaturedOnly);
      }
    }, 300);
    return () => clearTimeout(timer);
  }, [searchInput, selectedCategory, sortBy, isFeaturedOnly, paramSearch, updateUrl]);

  // Synchronize internal state when URL search params change
  useEffect(() => {
    setSelectedCategory(paramCategory);
  }, [paramCategory]);

  useEffect(() => {
    setIsFeaturedOnly(paramFeatured);
  }, [paramFeatured]);

  useEffect(() => {
    setSearchInput(paramSearch);
    setDebouncedSearch(paramSearch);
  }, [paramSearch]);

  // Load categories once on mount
  useEffect(() => {
    let isMounted = true;
    async function loadCategories() {
      try {
        const cats = await catalogService.getCategories();
        if (isMounted) {
          setCategories(cats);
        }
      } catch (err) {
        console.error('Failed to load categories:', err);
      }
    }
    loadCategories();
    return () => {
      isMounted = false;
    };
  }, []);

  // Backend-Driven Product Fetching
  useEffect(() => {
    let isCancelled = false;

    async function fetchProducts() {
      setIsLoading(true);
      setFetchError(null);
      try {
        const res = await catalogService.getProducts({
          categorySlug: selectedCategory === 'all' ? undefined : selectedCategory,
          searchQuery: debouncedSearch.trim() || undefined,
          sortBy: sortBy,
          isFeatured: isFeaturedOnly ? true : undefined,
          inStockOnly: inStockOnly || undefined,
          page: currentPage,
          limit: PAGE_SIZE,
        });

        if (!isCancelled) {
          setProducts(res.products);
          setTotalProducts(res.total);
        }
      } catch (err) {
        if (!isCancelled) {
          console.error('Failed to load products from backend:', err);
          setFetchError('تعذر الاتصال بالخادم لتحميل المنتجات. يرجى التحقق من الاتصال وإعادة المحاولة.');
          setProducts([]);
          setTotalProducts(0);
        }
      } finally {
        if (!isCancelled) {
          setIsLoading(false);
        }
      }
    }

    fetchProducts();

    return () => {
      isCancelled = true;
    };
  }, [selectedCategory, debouncedSearch, sortBy, isFeaturedOnly, currentPage, inStockOnly]);

  const handleCategorySelect = (categorySlug: string) => {
    setSelectedCategory(categorySlug);
    setCurrentPage(0);
    updateUrl(categorySlug, debouncedSearch, sortBy, isFeaturedOnly);
  };

  const handleSortChange = (newSort: 'bestseller' | 'price-asc' | 'price-desc' | 'newest') => {
    setSortBy(newSort);
    setCurrentPage(0);
    updateUrl(selectedCategory, debouncedSearch, newSort, isFeaturedOnly);
  };

  const handleClearFilters = () => {
    setSelectedCategory('all');
    setSearchInput('');
    setDebouncedSearch('');
    setSortBy('bestseller');
    setIsFeaturedOnly(false);
    setInStockOnly(false);
    setCurrentPage(0);
    router.push(pathname, { scroll: false });
  };

  const activeCategoryName = useMemo(() => {
    if (selectedCategory === 'all') return null;
    return categories.find((c) => c.slug === selectedCategory)?.nameAr || null;
  }, [selectedCategory, categories]);

  const totalPages = Math.max(1, Math.ceil(totalProducts / PAGE_SIZE));

  const baseUrl = getBaseSiteUrl();
  const breadcrumbSchema = buildBreadcrumbSchema([
    { name: 'الرئيسية', item: baseUrl },
    { name: 'المنتجات', item: `${baseUrl}/products` },
  ]);

  return (
    <div className="min-h-screen bg-[#0E0F11] text-[#FAF9F6] py-10" dir="rtl">
      {/* Schema.org BreadcrumbList JSON-LD */}
      <JsonLd data={breadcrumbSchema} id="catalog-breadcrumbs-schema" />

      <div className="container mx-auto px-4 sm:px-6 lg:px-8 max-w-7xl space-y-8">
        {/* Semantic Breadcrumb Navigation */}
        <nav className="flex items-center gap-2 text-xs text-zinc-400" aria-label="مسار التنقل">
          <Link href="/" className="hover:text-white transition-colors">
            الرئيسية
          </Link>
          <span aria-hidden="true" className="text-zinc-400">/</span>
          <Link
            href="/products"
            className={activeCategoryName ? 'hover:text-white transition-colors' : 'font-semibold text-white'}
            {...(!activeCategoryName ? { 'aria-current': 'page' } : {})}
          >
            الكتالوج
          </Link>
          {activeCategoryName && (
            <>
              <span aria-hidden="true" className="text-zinc-400">/</span>
              <span className="font-semibold text-[#C5A059]" aria-current="page">
                {activeCategoryName}
              </span>
            </>
          )}
        </nav>

        {/* Header & Page Title */}
        <div className="flex flex-col md:flex-row md:items-end justify-between gap-6 pb-6 border-b border-white/10">
          <div>
            <div className="inline-flex items-center gap-1.5 text-xs font-bold text-[#C5A059] mb-2 bg-[#C5A059]/10 border border-[#C5A059]/30 px-3 py-1 rounded-full">
              <Sparkles className="h-3.5 w-3.5 text-[#C5A059]" aria-hidden="true" />
              <span>تشكيلة VARELLION الحصرية</span>
            </div>
            <h1 className="text-3xl sm:text-4xl lg:text-5xl font-bold tracking-tight text-white">
              {activeCategoryName ? activeCategoryName : 'الكتالوج الفاخر'}
            </h1>
            <p className="text-xs sm:text-sm text-zinc-300 mt-2 max-w-xl leading-relaxed">
              تصفح مجموعتنا المختارة من الساعات الرجالية الكوارتز والمصنوعات الجلدية الطبيعية 100%. كل قطعة مشمولة بميزة <strong className="text-white font-bold">المعاينة قبل الدفع</strong> وشحن لـ 27 محافظة.
            </p>
          </div>

          {/* Count Badge & Active Filter Reset */}
          <div className="flex items-center gap-3">
            {(selectedCategory !== 'all' || debouncedSearch.trim() || sortBy !== 'bestseller' || isFeaturedOnly || inStockOnly) && (
              <button
                type="button"
                onClick={handleClearFilters}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-white/10 text-xs font-semibold text-zinc-300 hover:text-white hover:bg-white/5 transition-colors cursor-pointer"
              >
                <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                <span>إعادة ضبط الفلاتر</span>
              </button>
            )}

            <div className="px-3.5 py-1.5 rounded-lg border border-white/10 bg-[#141619] text-xs font-bold text-[#C5A059] tabular-nums font-mono">
              {totalProducts} {totalProducts === 1 ? 'قطعة متوفرة' : 'قطع متوفرة'}
            </div>
          </div>
        </div>

        {/* Control & Filter Bar */}
        <div className="p-4 rounded-2xl border border-white/10 bg-[#141619] shadow-sm space-y-4">
          {/* Category Tabs with RTL Scroll Affordance (FIND-05) */}
          <div className="relative">
            <div
              className="flex items-center gap-2 overflow-x-auto pb-2 scrollbar-none scroll-smooth touch-pan-x"
              role="group"
              aria-label="أقسام المنتجات"
              style={{ scrollbarWidth: 'none', WebkitOverflowScrolling: 'touch' }}
            >
              <button
                type="button"
                onClick={() => handleCategorySelect('all')}
                aria-pressed={selectedCategory === 'all'}
                className={`inline-flex min-h-[40px] items-center gap-2 px-4 py-2 rounded-xl text-xs font-bold transition-all cursor-pointer whitespace-nowrap border ${
                  selectedCategory === 'all'
                    ? 'bg-[#C5A059] text-[#0E0F11] border-[#C5A059] shadow-xs'
                    : 'bg-[#161920] text-zinc-400 border-white/10 hover:text-white hover:bg-white/5'
                }`}
              >
                <span>كافة القطع</span>
              </button>

              {/* Featured Products Tab (FIND-04) */}
              <button
                type="button"
                onClick={() => {
                  const nextFeatured = !isFeaturedOnly;
                  setIsFeaturedOnly(nextFeatured);
                  setCurrentPage(0);
                  updateUrl(selectedCategory, debouncedSearch, sortBy, nextFeatured);
                }}
                className={`inline-flex min-h-[40px] items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-bold transition-all cursor-pointer whitespace-nowrap border ${
                  isFeaturedOnly
                    ? 'bg-[#C5A059]/20 text-[#C5A059] border-[#C5A059]'
                    : 'bg-[#161920] text-zinc-400 border-white/10 hover:text-white hover:bg-white/5'
                }`}
                aria-pressed={isFeaturedOnly}
              >
                <Sparkles className="w-3.5 h-3.5 text-[#C5A059]" aria-hidden="true" />
                <span>القطع المميزة</span>
              </button>

            {categories.map((cat) => {
              const isSelected = selectedCategory === cat.slug;
              return (
                <button
                  key={cat.categoryId}
                  type="button"
                  onClick={() => handleCategorySelect(cat.slug)}
                  aria-pressed={isSelected}
                  className={`inline-flex min-h-[40px] items-center gap-2 px-4 py-2 rounded-xl text-xs font-bold transition-all cursor-pointer whitespace-nowrap border ${
                    isSelected
                      ? 'bg-[#C5A059] text-[#0E0F11] border-[#C5A059] shadow-xs'
                      : 'bg-[#161920] text-zinc-400 border-white/10 hover:text-white hover:bg-white/5'
                  }`}
                >
                  {cat.slug === 'watches' && <Watch className="w-3.5 h-3.5" />}
                  {cat.slug === 'leather-goods' && <Wallet className="w-3.5 h-3.5" />}
                  {cat.slug === 'accessories' && <Gem className="w-3.5 h-3.5" />}
                  <span>{cat.nameAr}</span>
                  {cat.productCount !== undefined && (
                    <span
                      className={`px-1.5 py-0.2 rounded-full text-[10px] font-mono ${
                        isSelected ? 'bg-[#0E0F11]/20 text-[#0E0F11]' : 'bg-white/10 text-zinc-400'
                      }`}
                    >
                      {cat.productCount}
                    </span>
                  )}
                </button>
              );
            })}
          </div>
          {/* RTL scroll affordance fade on left for mobile (FIND-05) */}
          <div className="pointer-events-none absolute inset-y-0 left-0 w-8 bg-gradient-to-r from-[#141619] to-transparent sm:hidden" aria-hidden="true" />
        </div>

          {/* Search, Sort, and In-Stock Controls */}
          <div className="flex flex-col sm:flex-row items-center justify-between gap-3 pt-3 border-t border-white/5">
            {/* Live Search Input */}
            <div className="relative w-full sm:w-80">
              <label htmlFor="catalog-search-input" className="sr-only">
                ابحث في كتالوج المنتجات
              </label>
              <Input
                id="catalog-search-input"
                type="text"
                placeholder="ابحث بالاسم، الموديل، أو كود الساعة..."
                value={searchInput}
                onChange={(e) => setSearchInput(e.target.value)}
                className="w-full pl-10 pr-9 bg-[#161920] border-white/10 text-white placeholder:text-zinc-400 focus:border-[#C5A059] text-xs h-10 rounded-xl"
              />
              <Search className="w-4 h-4 text-zinc-400 absolute right-3 top-1/2 -translate-y-1/2 pointer-events-none" aria-hidden="true" />
              {searchInput && (
                <button
                  type="button"
                  onClick={() => {
                    setSearchInput('');
                    setDebouncedSearch('');
                    updateUrl(selectedCategory, '', sortBy);
                  }}
                  className="absolute left-1 top-1/2 -translate-y-1/2 flex min-h-[32px] min-w-[32px] items-center justify-center rounded-md text-zinc-400 hover:text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500"
                  aria-label="مسح البحث"
                >
                  <X className="w-3.5 h-3.5" aria-hidden="true" />
                </button>
              )}
            </div>

            {/* Sort & Quick Stock Filter */}
            <div className="flex items-center gap-3 w-full sm:w-auto justify-between sm:justify-end">
              {/* In-Stock Toggle */}
              <label className="inline-flex items-center gap-2 cursor-pointer text-xs text-zinc-300 select-none">
                <input
                  type="checkbox"
                  checked={inStockOnly}
                  onChange={(e) => {
                    setInStockOnly(e.target.checked);
                    setCurrentPage(0);
                  }}
                  className="rounded border-white/20 bg-[#161920] text-[#C5A059] focus:ring-[#C5A059]"
                />
                <span>المتوفر فقط</span>
              </label>

              {/* Sort By Dropdown */}
              <div className="inline-flex items-center gap-2 rounded-xl border border-white/10 bg-[#161920] px-3 py-1.5 text-xs text-zinc-300">
                <ArrowUpDown className="w-3.5 h-3.5 text-[#C5A059]" />
                <select
                  value={sortBy}
                  onChange={(e) => handleSortChange(e.target.value as any)}
                  className="bg-transparent border-none text-xs font-semibold text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500 rounded cursor-pointer"
                  aria-label="ترتيب المنتجات"
                >
                  <option value="bestseller" className="bg-[#141619] text-white">الأكثر طلباً ومبيعاً</option>
                  <option value="price-asc" className="bg-[#141619] text-white">السعر: من الأقل للأعلى</option>
                  <option value="price-desc" className="bg-[#141619] text-white">السعر: من الأعلى للأقل</option>
                  <option value="newest" className="bg-[#141619] text-white">الأحدث وصولاً</option>
                </select>
              </div>
            </div>
          </div>

          {/* Active Filter Badges (FIND-04) */}
          {isFeaturedOnly && (
            <div className="flex items-center gap-2 pt-3 border-t border-white/5">
              <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-semibold bg-[#C5A059]/15 text-[#C5A059] border border-[#C5A059]/30">
                <Sparkles className="w-3.5 h-3.5 text-[#C5A059]" aria-hidden="true" />
                <span>تصفية: الإصدارات المميزة والأكثر طلباً</span>
                <button
                  type="button"
                  onClick={() => {
                    setIsFeaturedOnly(false);
                    setCurrentPage(0);
                    updateUrl(selectedCategory, debouncedSearch, sortBy, false);
                  }}
                  className="mr-1 flex min-h-[24px] min-w-[24px] items-center justify-center rounded-full text-zinc-400 hover:text-white transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500"
                  aria-label="إلغاء تصفية القطع المميزة"
                >
                  <X className="w-3.5 h-3.5" aria-hidden="true" />
                </button>
              </span>
            </div>
          )}
        </div>

        {/* Error Notice */}
        {fetchError && (
          <div
            role="alert"
            className="p-4 rounded-xl border border-rose-500/30 bg-rose-500/10 text-xs sm:text-sm text-rose-300 flex items-center justify-between"
          >
            <span>{fetchError}</span>
            <button
              type="button"
              onClick={handleClearFilters}
              className="underline font-bold hover:text-white"
            >
              إعادة التحميل
            </button>
          </div>
        )}

        {/* Products Grid */}
        <ProductGrid
          products={products}
          isLoading={isLoading}
          emptyTitle="لا توجد قطع مطابقة للبحث"
          emptyDescription="جرب تغيير كلمات البحث، أو اختيار قسم آخر، أو إلغاء تصفية المتوفر فقط."
        />

        {/* Pagination Controls */}
        {totalPages > 1 && !isLoading && (
          <div className="flex flex-col sm:flex-row items-center justify-between gap-4 pt-8 border-t border-white/10 text-xs text-zinc-400">
            <div>
              عرض صفحة <span className="font-bold text-white tabular-nums">{currentPage + 1}</span> من{' '}
              <span className="font-bold text-white tabular-nums">{totalPages}</span> (إجمالي{' '}
              <span className="font-bold text-white tabular-nums">{totalProducts}</span> قطعة)
            </div>

            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => setCurrentPage((p) => Math.max(0, p - 1))}
                disabled={currentPage === 0}
                className="inline-flex items-center gap-1 px-4 py-2 rounded-xl border border-white/10 bg-[#141619] text-zinc-300 hover:text-white hover:bg-white/5 disabled:opacity-40 transition-colors"
              >
                <ChevronRight className="w-4 h-4" />
                السابق
              </button>

              <div className="flex items-center gap-1 font-mono">
                {Array.from({ length: totalPages }).map((_, idx) => (
                  <button
                    key={idx}
                    type="button"
                    onClick={() => setCurrentPage(idx)}
                    className={`min-h-[40px] min-w-[40px] rounded-lg text-xs font-bold transition-colors ${
                      currentPage === idx
                        ? 'bg-[#C5A059] text-[#0E0F11]'
                        : 'text-zinc-400 hover:text-white hover:bg-white/5'
                    }`}
                  >
                    {idx + 1}
                  </button>
                ))}
              </div>

              <button
                type="button"
                onClick={() => setCurrentPage((p) => Math.min(totalPages - 1, p + 1))}
                disabled={currentPage >= totalPages - 1}
                className="inline-flex items-center gap-1 px-4 py-2 rounded-xl border border-white/10 bg-[#141619] text-zinc-300 hover:text-white hover:bg-white/5 disabled:opacity-40 transition-colors"
              >
                التالي
                <ChevronLeft className="w-4 h-4" />
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}

export default function ProductsPage() {
  return (
    <Suspense
      fallback={
        <div className="min-h-screen bg-[#0E0F11] flex items-center justify-center p-12">
          <div className="animate-spin rounded-full h-8 w-8 border-b-2 border-[#C5A059]" />
        </div>
      }
    >
      <ProductsContent />
    </Suspense>
  );
}
