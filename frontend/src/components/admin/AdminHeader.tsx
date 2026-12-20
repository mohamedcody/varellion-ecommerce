'use client';

import React from 'react';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { useAuth } from '@/context/AuthContext';
import {
  Menu,
  ShieldCheck,
  LogOut,
  ExternalLink,
} from 'lucide-react';

interface AdminHeaderProps {
  onOpenMobileMenu: () => void;
}

const ROUTE_NAMES: Record<string, string> = {
  '/admin/dashboard': 'لوحة المؤشرات العامة',
  '/admin/orders': 'إدارة وتنفيذ الطلبات',
  '/admin/customers': 'سجل العملاء والمشتريات',
};

export function AdminHeader({ onOpenMobileMenu }: AdminHeaderProps) {
  const pathname = usePathname();
  const { user, logout } = useAuth();

  const getPageTitle = () => {
    for (const [route, title] of Object.entries(ROUTE_NAMES)) {
      if (pathname === route || pathname.startsWith(route + '/')) {
        return title;
      }
    }
    return 'لوحة الإدارة';
  };

  return (
    <header className="h-16 border-b border-white/10 bg-[#111317]/80 backdrop-blur-md sticky top-0 z-20 px-4 md:px-6 flex items-center justify-between" dir="rtl">
      {/* Left: Mobile Hamburger & Page Title / Breadcrumbs */}
      <div className="flex items-center gap-3 md:gap-4">
        <button
          type="button"
          onClick={onOpenMobileMenu}
          className="lg:hidden p-2 rounded-lg text-gray-400 hover:text-white hover:bg-white/5 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C5A059]"
          aria-label="فتح القائمة الجانبية"
        >
          <Menu className="w-5 h-5" />
        </button>

        <div className="flex items-center gap-2">
          <span className="text-xs font-mono text-gray-400 hidden sm:inline">
            الإدارة /
          </span>
          <span className="text-base sm:text-lg font-bold text-white font-serif">
            {getPageTitle()}
          </span>
        </div>
      </div>

      {/* Right: Admin Profile & Actions */}
      <div className="flex items-center gap-2 sm:gap-3">
        {/* Storefront Link Icon */}
        <Link
          href="/"
          target="_blank"
          rel="noopener noreferrer"
          className="p-2 rounded-lg text-gray-400 hover:text-white hover:bg-white/5 transition-colors hidden sm:flex items-center gap-1.5 text-xs font-medium focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C5A059]"
          title="معاينة المتجر"
        >
          <span>المتجر</span>
          <ExternalLink className="w-3.5 h-3.5 text-gray-400" />
        </Link>

        {/* Admin Identity Chip */}
        <div className="flex items-center gap-2 py-1.5 px-3 rounded-full bg-white/[0.04] border border-white/10">
          <ShieldCheck className="w-4 h-4 text-[#C5A059]" />
          <span className="text-xs font-medium text-zinc-200 max-w-[120px] sm:max-w-[160px] truncate">
            {user?.username || user?.email?.split('@')[0] || 'Admin'}
          </span>
          <span className="text-xs font-mono uppercase px-2 py-0.5 rounded bg-[#C5A059]/15 text-[#C5A059] border border-[#C5A059]/30 font-bold hidden sm:inline">
            ADMIN
          </span>
        </div>

        {/* Logout Trigger */}
        <button
          onClick={() => logout()}
          className="p-2 rounded-lg text-gray-400 hover:text-red-400 hover:bg-red-500/10 transition-colors cursor-pointer"
          title="تسجيل الخروج"
          aria-label="تسجيل الخروج من الإدارة"
        >
          <LogOut className="w-4 h-4" />
        </button>
      </div>
    </header>
  );
}
