'use client';

import * as React from 'react';
import { useRouter } from 'next/navigation';
import { Search, X, ArrowLeft, Watch, Wallet, Sparkles } from 'lucide-react';
import Link from 'next/link';
import { Dialog } from '@/components/ui/Dialog';

interface SearchDialogProps {
  isOpen: boolean;
  onClose: () => void;
}

const POPULAR_SEARCHES = [
  { label: 'ساعة رجالية كلاسيك جلد طبيعي', category: 'watches', href: '/products?category=watches&search=ساعة' },
  { label: 'محفظة كروت جلد طبيعي بحماية RFID', category: 'leather-goods', href: '/products?category=leather-goods&search=محفظة' },
  { label: 'ساعة كرونوغراف ستانلس ستيل مقاومة للماء', category: 'watches', href: '/products?category=watches&search=كرونوغراف' },
  { label: 'حامل بطاقات ذكي وجلد فاخر', category: 'leather-goods', href: '/products?category=leather-goods&search=بطاقات' },
  { label: 'أزرار أكمام وإكسسوارات بدل رجالية', category: 'accessories', href: '/products?category=accessories' },
];

export function SearchDialog({ isOpen, onClose }: SearchDialogProps) {
  const router = useRouter();
  const [query, setQuery] = React.useState('');
  const inputRef = React.useRef<HTMLInputElement>(null);

  React.useEffect(() => {
    if (isOpen) {
      setTimeout(() => inputRef.current?.focus(), 50);
    } else {
      setQuery('');
    }
  }, [isOpen]);

  const filteredSearches = query.trim()
    ? POPULAR_SEARCHES.filter((item) =>
        item.label.toLowerCase().includes(query.toLowerCase())
      )
    : POPULAR_SEARCHES;

  return (
    <Dialog
      isOpen={isOpen}
      onClose={onClose}
      title="البحث عن منتجات VARELLION"
      className="p-0 overflow-hidden max-w-xl bg-obsidian-900 border-obsidian-700 [&_h2]:text-ivory-50 [&>button]:text-zinc-300 [&>button:hover]:bg-white/10 [&>button:hover]:text-white"
    >
      <div className="border-b border-obsidian-800 p-4 bg-obsidian-950">
        {/* Polite Live Region for Search Results Count */}
        <div className="sr-only" role="status" aria-live="polite" aria-atomic="true">
          {query.trim() ? `تم العثور على ${filteredSearches.length} نتائج مقترحة` : ''}
        </div>

        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (query.trim()) {
              router.push(`/products?search=${encodeURIComponent(query.trim())}`);
              onClose();
            }
          }}
          className="flex items-center gap-3"
          role="search"
        >
          <Search className="h-5 w-5 text-gold-500 shrink-0" aria-hidden="true" />
          <input
            ref={inputRef}
            type="search"
            name="q"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="ابحث عن ساعة، محفظة، إكسسوار معين…"
            className="w-full bg-transparent text-sm text-ivory-50 placeholder:text-zinc-400 focus:outline-none"
            spellCheck={false}
            autoComplete="off"
            aria-label="البحث عن منتجات VARELLION"
          />
          {query && (
            <button
              type="button"
              onClick={() => setQuery('')}
              className="flex min-h-[44px] min-w-[44px] items-center justify-center rounded-lg text-zinc-300 hover:bg-white/10 hover:text-white transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500"
              aria-label="مسح نص البحث"
            >
              <X className="h-4 w-4" aria-hidden="true" />
            </button>
          )}
        </form>
      </div>

      <div className="p-4 max-h-80 overflow-y-auto">
        <div className="mb-2 flex items-center justify-between text-xs font-semibold text-zinc-300">
          <span>{query ? 'نتائج مقترحة' : 'عمليات البحث الأكثر شيوعاً في مصر'}</span>
          <span className="inline-flex items-center gap-1 text-[11px] text-gold-500">
            <Sparkles className="h-3 w-3 text-gold-500" aria-hidden="true" />
            <span>منتجات أصلية 100%</span>
          </span>
        </div>

        <ul className="space-y-1" role="list">
          {filteredSearches.map((item, index) => (
            <li key={index}>
              <Link
                href={item.href}
                onClick={onClose}
                className="flex items-center justify-between rounded-lg px-3 py-2.5 text-sm text-ivory-100 hover:bg-white/10 hover:text-white transition-colors group focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500"
              >
                <div className="flex items-center gap-3">
                  {item.category === 'watches' ? (
                    <Watch className="h-4 w-4 text-gold-500" aria-hidden="true" />
                  ) : (
                    <Wallet className="h-4 w-4 text-gold-500" aria-hidden="true" />
                  )}
                  <span>{item.label}</span>
                </div>
                <ArrowLeft
                  className="h-4 w-4 text-zinc-400 opacity-0 group-hover:opacity-100 transition-opacity"
                  aria-hidden="true"
                />
              </Link>
            </li>
          ))}
          {filteredSearches.length === 0 && (
            <div className="py-8 text-center text-sm text-zinc-300">
              لا توجد نتائج مطابقة لـ &ldquo;{query}&rdquo;. جرب كلمات أخرى مثل &ldquo;ساعة&rdquo; أو &ldquo;محفظة&rdquo;.
            </div>
          )}
        </ul>
      </div>

      <div className="border-t border-obsidian-800 bg-obsidian-950/80 px-4 py-2.5 flex items-center justify-between text-xs text-zinc-300">
        <span>اضغط <kbd className="rounded border border-obsidian-700 bg-obsidian-900 px-1.5 py-0.5 font-mono text-[10px] text-ivory-100">ESC</kbd> للإغلاق</span>
        <Link
          href="/products"
          onClick={onClose}
          className="font-medium text-gold-500 hover:underline"
        >
          عرض الكتالوج بالكامل
        </Link>
      </div>
    </Dialog>
  );
}
