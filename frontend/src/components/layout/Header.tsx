'use client';

import * as React from 'react';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import {
  Menu,
  Search,
  ShoppingBag,
  User,
  ShieldCheck,
  Truck,
  RotateCcw,
  Sparkles,
  LogOut,
  ChevronDown,
  LayoutDashboard,
  PackageCheck,
  Users,
} from 'lucide-react';
import { siteConfig } from '@/config/site';
import { Badge } from '@/components/ui/Badge';
import { MobileNav } from '@/components/layout/MobileNav';
import { SearchDialog } from '@/components/layout/SearchDialog';
import { useCart } from '@/context/CartContext';
import { useAuth } from '@/context/AuthContext';
import { cn } from '@/lib/utils';

interface HeaderProps {
  cartItemCount?: number;
  onOpenCart?: () => void;
}

export function Header({ cartItemCount, onOpenCart }: HeaderProps) {
  const pathname = usePathname();
  const isAdminRoute = Boolean(pathname?.startsWith('/admin'));

  const [isMobileNavOpen, setIsMobileNavOpen] = React.useState(false);
  const [isSearchOpen, setIsSearchOpen] = React.useState(false);

  const { totalItems, openCart } = useCart();
  const { user, isAuthenticated, logout } = useAuth();
  const [isUserMenuOpen, setIsUserMenuOpen] = React.useState(false);
  const userMenuRef = React.useRef<HTMLDivElement>(null);
  const effectiveCartCount =
    cartItemCount !== undefined ? cartItemCount : totalItems;
  const handleCartClick = onOpenCart || openCart;

  // Close user dropdown menu when clicking outside or pressing Escape
  React.useEffect(() => {
    if (isAdminRoute || !isUserMenuOpen) return;

    const handleClickOutside = (e: MouseEvent) => {
      if (
        userMenuRef.current &&
        !userMenuRef.current.contains(e.target as Node)
      ) {
        setIsUserMenuOpen(false);
      }
    };

    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setIsUserMenuOpen(false);
      }
    };

    document.addEventListener('mousedown', handleClickOutside);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [isAdminRoute, isUserMenuOpen]);

  // Global keyboard shortcut for Search (Ctrl+K / Cmd+K)
  React.useEffect(() => {
    if (isAdminRoute) return;

    const handleKeyDown = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key === 'k') {
        e.preventDefault();
        setIsSearchOpen((prev) => !prev);
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [isAdminRoute]);

  // Completely isolate admin dashboard from public consumer header
  if (isAdminRoute) {
    return null;
  }

  return (
    <>
      {/* 1. Top Announcement Bar — Trust & Delivery Signals */}
      <div className="w-full bg-obsidian-950 text-ivory-50 text-xs sm:text-xs py-2 px-4 border-b border-obsidian-800">
        <div className="container mx-auto flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-3 mx-auto sm:mx-0">
            <span className="inline-flex items-center gap-1.5 font-medium">
              <Truck className="h-3.5 w-3.5 text-gold-500" aria-hidden="true" />
              <span>شحن سريع لـ 27 محافظة في مصر</span>
            </span>
            <span className="hidden md:inline text-white/30">|</span>
            <span className="hidden md:inline-flex items-center gap-1.5 text-white/90">
              <ShieldCheck
                className="h-3.5 w-3.5 text-gold-500"
                aria-hidden="true"
              />
              <span>معاينة المنتج وفحصه قبل الاستلام والدفع عند الاستلام</span>
            </span>
          </div>

          <div className="hidden sm:flex items-center gap-4 text-xs text-white/80">
            <Link
              href="/track-order"
              className="inline-flex items-center gap-1 text-gold-500 hover:underline transition-colors font-semibold cursor-pointer"
            >
              <Truck className="h-3 w-3 text-gold-500" aria-hidden="true" />
              <span>تتبع طلبك</span>
            </Link>
            <span className="text-white/30">|</span>
            <span className="inline-flex items-center gap-1">
              <RotateCcw className="h-3 w-3 text-gold-500" aria-hidden="true" />
              <span>ضمان استبدال 14 يوماً</span>
            </span>
            <span className="text-white/80">
              العملة:{' '}
              <strong className="text-white font-bold">ج.م (EGP)</strong>
            </span>
          </div>
        </div>
      </div>

      {/* 2. Main Sticky Header */}
      <header className="sticky top-0 z-40 w-full border-b border-obsidian-800 bg-obsidian-950/95 backdrop-blur-md transition-[background-color,border-color,box-shadow] duration-200">
        <div className="container mx-auto flex h-16 items-center justify-between px-3 sm:px-6 lg:px-8">
          {/* Right Section (in RTL): Mobile Hamburger + Brand Logo */}
          <div className="flex items-center gap-3 lg:gap-8">
            <button
              type="button"
              onClick={() => setIsMobileNavOpen(true)}
              className="flex lg:hidden min-h-[44px] min-w-[44px] items-center justify-center rounded-lg text-white/90 hover:bg-white/10 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500 transition-colors cursor-pointer"
              aria-label="فتح القائمة الرئيسية للمتجر"
            >
              <Menu className="h-6 w-6" aria-hidden="true" />
            </button>

            {/* Bespoke Luxury Typographic Brand Logo */}
            <Link
              href="/"
              className="flex items-center gap-2.5 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500 rounded-lg py-1 px-1 transition-transform active:scale-98"
              aria-label="الصفحة الرئيسية لـ VARELLION"
            >
              <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-obsidian-900 text-gold-500 font-cinzel font-bold text-xl shadow-xs border border-gold-500/40">
                V
              </span>
              <div className="hidden sm:flex flex-col text-start">
                <span className="font-cinzel font-bold text-lg tracking-[0.14em] text-white leading-none">
                  VARELLION
                </span>
                <span className="text-xs uppercase font-bold tracking-[0.24em] text-gold-500 leading-tight mt-0.5">
                  Accessories & Time
                </span>
              </div>
            </Link>

            {/* Desktop Navigation Links */}
            <nav
              className="hidden lg:flex items-center gap-6 text-sm font-semibold"
              aria-label="التنقل الرئيسي"
            >
              {siteConfig.mainNav.map((item) => {
                const isActive = pathname === item.href;
                return (
                  <Link
                    key={item.href}
                    href={item.href}
                    className={cn(
                      'relative py-1 transition-colors hover:text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500 rounded-sm',
                      isActive
                        ? 'text-gold-500 font-bold'
                        : 'text-white/75'
                    )}
                  >
                    <span>{item.titleAr}</span>
                    {item.badge && (
                      <span className="mr-1.5 inline-block rounded-md bg-gold-500/15 text-gold-500 border border-gold-500/30 px-1.5 py-0.2 text-xs font-bold">
                        {item.badge}
                      </span>
                    )}
                    {isActive && (
                      <span className="absolute inset-x-0 -bottom-5 h-0.5 bg-gold-500 rounded-full" />
                    )}
                  </Link>
                );
              })}
            </nav>
          </div>

          {/* Left Section (in RTL): Search, Account, Cart */}
          <div className="flex items-center gap-1.5 sm:gap-2.5">
            {/* Search Trigger Button */}
            <button
              type="button"
              onClick={() => setIsSearchOpen(true)}
              className="flex min-h-[44px] items-center gap-2 rounded-xl px-3 py-1.5 text-white/80 hover:bg-white/10 hover:text-white border border-white/10 transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500"
              aria-label="البحث عن منتجات VARELLION"
            >
              <Search className="h-4 w-4 text-gold-500" aria-hidden="true" />
              <span className="hidden xl:inline text-xs">
                ابحث عن ساعة أو محفظة…
              </span>
              <kbd className="hidden lg:inline-flex items-center rounded border border-white/20 bg-white/10 px-1.5 py-0.5 font-mono text-xs text-white/70">
                ⌘K
              </kbd>
            </button>

            {/* Account / User Trigger */}
            {isAuthenticated && user ? (
              <div className="relative" ref={userMenuRef}>
                <button
                  type="button"
                  onClick={() => setIsUserMenuOpen((prev) => !prev)}
                  className={cn(
                    'flex min-h-[44px] items-center gap-2 rounded-xl px-3 py-1.5 text-xs font-bold transition-colors cursor-pointer',
                    'border border-obsidian-800 bg-obsidian-900 hover:bg-obsidian-850 shadow-xs text-white',
                    'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500',
                    isUserMenuOpen &&
                      'bg-obsidian-850 border-gold-500/60 ring-2 ring-gold-500/20'
                  )}
                  aria-expanded={isUserMenuOpen}
                  aria-haspopup="menu"
                  aria-label={`قائمة حساب المستخدم: ${user.username}`}
                >
                  <span className="flex h-7 w-7 items-center justify-center rounded-full bg-obsidian-950 text-gold-500 border border-gold-500/40 text-xs font-bold shadow-xs shrink-0">
                    {user.username
                      ? user.username.charAt(0).toUpperCase()
                      : 'V'}
                  </span>
                  <span className="hidden md:inline-block max-w-[130px] truncate text-white font-medium">
                    {user.username || 'حسابي'}
                  </span>
                  <ChevronDown
                    className={cn(
                      'h-3.5 w-3.5 text-white/70 transition-transform duration-200',
                      isUserMenuOpen && 'rotate-180 text-white'
                    )}
                    aria-hidden="true"
                  />
                </button>

                {/* Dropdown Menu */}
                {isUserMenuOpen && (
                  <div
                    role="menu"
                    aria-orientation="vertical"
                    className={cn(
                      'absolute end-0 mt-2.5 w-64 rounded-xl border border-obsidian-800 bg-obsidian-900 p-2.5 shadow-xl z-50 text-white',
                      'animate-in fade-in-0 zoom-in-95 duration-150 text-xs space-y-1.5',
                      'ring-1 ring-black/40'
                    )}
                  >
                    {/* User Header Profile Card */}
                    <div role="none" className="flex items-center gap-3 p-2.5 rounded-lg bg-obsidian-950/80 border border-obsidian-800 text-start">
                      <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-obsidian-900 text-gold-500 font-cinzel font-bold text-sm border border-gold-500/35">
                        {user.username
                          ? user.username.charAt(0).toUpperCase()
                          : 'V'}
                      </div>
                      <div className="min-w-0 flex-1">
                        <div className="flex items-center justify-between gap-1">
                          <p className="font-bold text-white text-xs truncate">
                            {user.username}
                          </p>
                          {user.role === 'ADMIN' ? (
                            <Badge
                              variant="luxury"
                              className="text-xs py-0 px-1.5 shrink-0"
                            >
                              أدمن
                            </Badge>
                          ) : (
                            <span className="text-xs text-gold-500 font-bold shrink-0">
                              عميل VARELLION
                            </span>
                          )}
                        </div>
                        <p className="text-xs text-white/60 truncate mt-0.5">
                          {user.email}
                        </p>
                      </div>
                    </div>

                    <div role="group" aria-label="روابط الحساب" className="pt-1 space-y-1">
                      <Link
                        href="/profile"
                        role="menuitem"
                        onClick={() => setIsUserMenuOpen(false)}
                        className="flex items-center gap-2.5 px-3 py-2 rounded-lg text-white hover:bg-obsidian-800 font-semibold transition-colors text-start group"
                      >
                        <div className="h-7 w-7 rounded-md bg-obsidian-800 flex items-center justify-center text-white group-hover:bg-gold-500 group-hover:text-obsidian-950 transition-colors shrink-0">
                          <User className="h-4 w-4" aria-hidden="true" />
                        </div>
                        <div className="flex flex-col">
                          <span className="text-xs font-bold">
                            الملف الشخصي وعناويني
                          </span>
                          <span className="text-xs text-white/60 font-normal">
                            إدارة العناوين والبيانات
                          </span>
                        </div>
                      </Link>

                      <Link
                        href="/track-order"
                        role="menuitem"
                        onClick={() => setIsUserMenuOpen(false)}
                        className="flex items-center gap-2.5 px-3 py-2 rounded-lg text-white hover:bg-obsidian-800 font-semibold transition-colors text-start group"
                      >
                        <div className="h-7 w-7 rounded-md bg-gold-500/20 flex items-center justify-center text-gold-500 group-hover:bg-gold-500 group-hover:text-obsidian-950 transition-colors shrink-0">
                          <Truck className="h-4 w-4" aria-hidden="true" />
                        </div>
                        <div className="flex flex-col">
                          <span className="text-xs font-bold">تتبع طلباتي</span>
                          <span className="text-xs text-white/60 font-normal">
                            متابعة شحناتك الحالية
                          </span>
                        </div>
                      </Link>

                      {user.role === 'ADMIN' && (
                        <div role="group" aria-labelledby="admin-menu-group-label" className="pt-1 space-y-1 border-t border-obsidian-800 mt-1">
                          <p id="admin-menu-group-label" role="presentation" className="px-3 pt-1 pb-0.5 text-xs font-bold uppercase tracking-wider text-white/60">
                            إدارة المتجر
                          </p>

                          <Link
                            href="/admin/dashboard"
                            role="menuitem"
                            onClick={() => setIsUserMenuOpen(false)}
                            className="flex items-center gap-2.5 px-3 py-2 rounded-lg text-white hover:bg-obsidian-800 font-semibold transition-colors text-start group"
                          >
                            <div className="h-7 w-7 rounded-md bg-obsidian-800 flex items-center justify-center text-white group-hover:bg-gold-500 group-hover:text-obsidian-950 transition-colors shrink-0">
                              <LayoutDashboard
                                className="h-4 w-4"
                                aria-hidden="true"
                              />
                            </div>
                            <div className="flex flex-col">
                              <span className="text-xs font-bold">
                                لوحة تحكم الإدارة
                              </span>
                              <span className="text-xs text-white/60 font-normal">
                                الإحصائيات ونظرة عامة
                              </span>
                            </div>
                          </Link>

                          <Link
                            href="/admin/orders"
                            role="menuitem"
                            onClick={() => setIsUserMenuOpen(false)}
                            className="flex items-center gap-2.5 px-3 py-2 rounded-lg text-white hover:bg-obsidian-800 font-semibold transition-colors text-start group"
                          >
                            <div className="h-7 w-7 rounded-md bg-gold-500/20 flex items-center justify-center text-gold-500 group-hover:bg-gold-500 group-hover:text-obsidian-950 transition-colors shrink-0">
                              <PackageCheck
                                className="h-4 w-4"
                                aria-hidden="true"
                              />
                            </div>
                            <div className="flex flex-col">
                              <span className="text-xs font-bold">
                                الطلبات الواردة
                              </span>
                              <span className="text-xs text-white/60 font-normal">
                                متابعة وتحديث حالات الطلبات
                              </span>
                            </div>
                          </Link>

                          <Link
                            href="/admin/customers"
                            role="menuitem"
                            onClick={() => setIsUserMenuOpen(false)}
                            className="flex items-center gap-2.5 px-3 py-2 rounded-lg text-white hover:bg-obsidian-800 font-semibold transition-colors text-start group"
                          >
                            <div className="h-7 w-7 rounded-md bg-obsidian-800 flex items-center justify-center text-white group-hover:bg-gold-500 group-hover:text-obsidian-950 transition-colors shrink-0">
                              <Users className="h-4 w-4" aria-hidden="true" />
                            </div>
                            <div className="flex flex-col">
                              <span className="text-xs font-bold">
                                بروفايلات العملاء
                              </span>
                              <span className="text-xs text-white/60 font-normal">
                                إدارة العملاء وحساباتهم
                              </span>
                            </div>
                          </Link>
                        </div>
                      )}
                    </div>

                    <div role="separator" className="my-1 border-t border-obsidian-800" />

                    <button
                      type="button"
                      role="menuitem"
                      onClick={async () => {
                        setIsUserMenuOpen(false);
                        await logout();
                      }}
                      className="flex w-full items-center gap-2.5 px-3 py-2 rounded-lg text-rose-400 hover:bg-rose-500/10 font-bold transition-colors cursor-pointer text-start group"
                    >
                      <div className="h-7 w-7 rounded-md bg-rose-500/15 flex items-center justify-center text-rose-400 group-hover:bg-rose-500 group-hover:text-white transition-colors shrink-0">
                        <LogOut className="h-4 w-4" aria-hidden="true" />
                      </div>
                      <span className="text-xs">تسجيل الخروج</span>
                    </button>
                  </div>
                )}
              </div>
            ) : (
              <Link
                href="/login"
                className="flex min-h-[44px] min-w-[44px] items-center justify-center rounded-lg text-white/70 hover:bg-white/10 hover:text-white transition-colors border border-transparent sm:border-white/15 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500 cursor-pointer"
                aria-label="تسجيل الدخول إلى حسابك"
                title="تسجيل الدخول"
              >
                <User className="h-5 w-5" aria-hidden="true" />
              </Link>
            )}

            {/* Shopping Cart Trigger */}
            <button
              type="button"
              onClick={handleCartClick}
              className="relative flex min-h-[44px] items-center gap-2 rounded-lg bg-obsidian-900 text-white hover:bg-obsidian-850 px-3.5 transition-colors border border-gold-500/40 shadow-xs focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold-500 cursor-pointer"
              aria-label={`سلة المشتريات، تحتوي على ${effectiveCartCount} قطع`}
            >
              <ShoppingBag
                className="h-4 w-4 text-gold-500"
                aria-hidden="true"
              />
              <span className="hidden sm:inline text-xs font-bold">السلة</span>
              {effectiveCartCount > 0 ? (
                <span className="flex h-5 w-5 items-center justify-center rounded-full bg-gold-500 text-obsidian-950 text-xs font-bold shadow-xs animate-in zoom-in">
                  {effectiveCartCount}
                </span>
              ) : (
                <span className="flex h-5 w-5 items-center justify-center rounded-full bg-white/10 text-white text-xs font-semibold">
                  0
                </span>
              )}
            </button>
          </div>
        </div>
      </header>

      {/* 3. Overlay Drawers & Modals */}
      <MobileNav
        isOpen={isMobileNavOpen}
        onClose={() => setIsMobileNavOpen(false)}
        onOpenSearch={() => setIsSearchOpen(true)}
      />

      <SearchDialog
        isOpen={isSearchOpen}
        onClose={() => setIsSearchOpen(false)}
      />
    </>
  );
}
