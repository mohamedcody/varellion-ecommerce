'use client';

import React, { useState } from 'react';
import { AdminGuard } from '@/components/auth/AdminGuard';
import { AdminSidebar } from '@/components/admin/AdminSidebar';
import { AdminHeader } from '@/components/admin/AdminHeader';

export default function AdminLayout({ children }: { children: React.ReactNode }) {
  const [isMobileMenuOpen, setIsMobileMenuOpen] = useState(false);

  return (
    <AdminGuard>
      <div className="min-h-screen bg-[#090A0C] text-[#F3F4F6] flex flex-col lg:flex-row antialiased" dir="rtl">
        {/* Desktop Fixed Sidebar */}
        <aside className="hidden lg:block w-[260px] shrink-0 border-l border-white/10 bg-[#111317]/90 backdrop-blur-md sticky top-0 h-screen z-30">
          <AdminSidebar />
        </aside>

        {/* Main Content Area */}
        <div className="flex-1 flex flex-col min-w-0">
          {/* Persistent Admin Header */}
          <AdminHeader onOpenMobileMenu={() => setIsMobileMenuOpen(true)} />

          {/* Page Content */}
          <main className="flex-1 p-4 md:p-6 lg:p-8 max-w-7xl w-full mx-auto">
            {children}
          </main>
        </div>

        {/* Mobile Sidebar Drawer */}
        <AdminSidebar
          isMobile
          isOpen={isMobileMenuOpen}
          onClose={() => setIsMobileMenuOpen(false)}
        />
      </div>
    </AdminGuard>
  );
}
