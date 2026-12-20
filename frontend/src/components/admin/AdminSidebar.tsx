'use client';

import React from 'react';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import {
  LayoutDashboard,
  Package,
  Tags,
  FolderTree,
  Users,
  Store,
  ChevronLeft,
} from 'lucide-react';
import { Sheet } from '@/components/ui/Sheet';

interface AdminSidebarProps {
  isMobile?: boolean;
  isOpen?: boolean;
  onClose?: () => void;
}

interface NavItem {
  name: string;
  href: string;
  icon: React.ComponentType<{ className?: string }>;
  badge: string | null;
  disabled?: boolean;
}

const NAV_ITEMS: NavItem[] = [
  {
    name: 'لوحة المؤشرات',
    href: '/admin/dashboard',
    icon: LayoutDashboard,
    badge: null,
  },
  {
    name: 'إدارة الطلبات',
    href: '/admin/orders',
    icon: Package,
    badge: null,
  },
  {
    name: 'كتالوج المنتجات',
    href: '/admin/products',
    icon: Tags,
    badge: 'قريباً',
    disabled: true,
  },
  {
    name: 'أقسام المتجر',
    href: '/admin/categories',
    icon: FolderTree,
    badge: 'قريباً',
    disabled: true,
  },
  {
    name: 'سجل العملاء',
    href: '/admin/customers',
    icon: Users,
    badge: null,
  },
];

export function AdminSidebar({
  isMobile = false,
  isOpen = false,
  onClose = () => {},
}: AdminSidebarProps) {
  const pathname = usePathname();

  const sidebarContent = (
    <div className="flex flex-col h-full select-none" dir="rtl">
      {/* Brand Header */}
      <div className="p-6 border-b border-white/10 flex items-center justify-between">
        <Link href="/admin/dashboard" className="block rounded-sm focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C5A059]" onClick={isMobile ? onClose : undefined}>
          <span className="font-serif text-xl tracking-[0.2em] font-bold text-[#C5A059]">
            VARELLION
          </span>
          <div className="flex items-center gap-2 mt-1">
            <span className="inline-block w-1.5 h-1.5 rounded-full bg-[#10B981] animate-pulse" />
            <span className="text-xs tracking-wider uppercase font-mono text-zinc-400">
              لوحة الإدارة | Admin Portal
            </span>
          </div>
        </Link>
      </div>

      {/* Navigation Links */}
      <nav className="flex-1 px-3 py-6 space-y-1.5 overflow-y-auto">
        <div className="px-3 mb-2 text-xs font-semibold tracking-wider text-zinc-400 uppercase">
          القائمة الرئيسية
        </div>
        {NAV_ITEMS.map((item) => {
          const isActive = pathname === item.href || (item.href !== '/admin/dashboard' && pathname.startsWith(item.href));
          const Icon = item.icon;

          if (item.disabled) {
            return (
              <div
                key={item.href}
                className="flex items-center justify-between px-3.5 py-3 rounded-xl text-sm font-medium text-zinc-400 bg-white/[0.01] cursor-not-allowed select-none opacity-80"
                title={`${item.name} (قيد الإعداد والتطوير)`}
              >
                <div className="flex items-center gap-3">
                  <Icon className="w-5 h-5 text-zinc-400" aria-hidden="true" />
                  <span>{item.name}</span>
                </div>
                {item.badge && (
                  <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-zinc-800 text-zinc-400 border border-zinc-700/50">
                    {item.badge}
                  </span>
                )}
              </div>
            );
          }

          return (
            <Link
              key={item.href}
              href={item.href}
              onClick={isMobile ? onClose : undefined}
              className={`group flex items-center justify-between px-3.5 py-3 rounded-xl text-sm font-medium transition-all duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] ${
                isActive
                  ? 'bg-[#C5A059]/15 text-[#FAF9F6] border-r-2 border-[#C5A059] shadow-xs font-bold'
                  : 'text-zinc-400 hover:text-white hover:bg-white/[0.04]'
              }`}
            >
              <div className="flex items-center gap-3">
                <Icon
                  className={`w-5 h-5 transition-transform duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] group-hover:scale-110 ${
                    isActive ? 'text-[#C5A059]' : 'text-zinc-400 group-hover:text-zinc-300'
                  }`}
                />
                <span>{item.name}</span>
              </div>
              {isActive && (
                <ChevronLeft className="w-4 h-4 text-[#C5A059]" />
              )}
            </Link>
          );
        })}
      </nav>

      {/* Footer Storefront Link */}
      <div className="p-4 border-t border-white/10 bg-[#0B0C0F]">
        <Link
          href="/"
          className="flex items-center justify-center gap-2.5 w-full py-2.5 px-3 rounded-lg text-xs font-medium text-gray-400 hover:text-white hover:bg-white/5 transition-colors border border-white/5"
        >
          <Store className="w-4 h-4 text-[#C5A059]" />
          <span>العودة للمتجر الرئيسي</span>
        </Link>
      </div>
    </div>
  );

  if (isMobile) {
    return (
      <Sheet isOpen={isOpen} onClose={onClose} side="right" className="bg-[#111317] border-l border-white/10 p-0 max-w-[280px]">
        {sidebarContent}
      </Sheet>
    );
  }

  return sidebarContent;
}
