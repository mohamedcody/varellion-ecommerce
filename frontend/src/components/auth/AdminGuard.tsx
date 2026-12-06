'use client';

import React, { useEffect } from 'react';
import { useRouter, usePathname } from 'next/navigation';
import Link from 'next/link';
import { useAuth } from '@/context/AuthContext';
import { ShieldAlert, ArrowLeft, LogOut } from 'lucide-react';
import { Button } from '@/components/ui/Button';

export interface AdminGuardProps {
  children: React.ReactNode;
}

export function AdminGuard({ children }: AdminGuardProps) {
  const { user, isAuthenticated, isLoading, logout } = useAuth();
  const router = useRouter();
  const pathname = usePathname();

  useEffect(() => {
    if (!isLoading && !isAuthenticated) {
      const redirectUrl = pathname ? `/login?redirect=${encodeURIComponent(pathname)}` : '/login';
      router.push(redirectUrl);
    }
  }, [isAuthenticated, isLoading, pathname, router]);

  // Loading luxury skeleton
  if (isLoading) {
    return (
      <div className="min-h-screen bg-[#090A0C] flex items-center justify-center p-6" dir="rtl">
        <div className="max-w-md w-full space-y-6 text-center animate-pulse">
          <div className="w-16 h-16 mx-auto rounded-2xl bg-white/5 border border-white/10 flex items-center justify-center">
            <div className="w-8 h-8 rounded-full border-2 border-[#876725] border-t-transparent animate-spin" />
          </div>
          <div className="space-y-2">
            <div className="h-5 bg-white/10 rounded-md w-48 mx-auto" />
            <div className="h-3 bg-white/5 rounded-md w-64 mx-auto" />
          </div>
        </div>
      </div>
    );
  }

  // Guest redirection state
  if (!isAuthenticated) {
    return null;
  }

  // Unauthorized non-admin view (403 Forbidden)
  if (user?.role !== 'ADMIN') {
    return (
      <div className="min-h-screen bg-[#090A0C] text-[#F3F4F6] flex items-center justify-center p-4" dir="rtl">
        <div className="max-w-lg w-full bg-[#111317] border border-red-500/20 rounded-2xl p-8 shadow-2xl text-center space-y-6">
          <div className="w-16 h-16 mx-auto rounded-full bg-red-500/10 border border-red-500/30 flex items-center justify-center text-red-400">
            <ShieldAlert className="w-8 h-8" />
          </div>

          <div className="space-y-2">
            <h1 className="text-2xl font-bold font-serif tracking-wide text-white">
              غير مصرح لك بالدخول (403)
            </h1>
            <p className="text-sm text-gray-400 leading-relaxed">
              منطقة الإدارة والتشغيل لمتجر <span className="text-[#C5A059] font-semibold">VARELLION</span> مخصصة للمسؤولين المعتمدين فقط. حسابك الحالي مسجل كـ <span className="text-red-400 font-mono">({user?.email})</span> ولا يمتلك الصلاحيات المطلوبة.
            </p>
          </div>

          <div className="pt-2 flex flex-col sm:flex-row gap-3 justify-center">
            <Link href="/" className="w-full sm:w-auto">
              <Button variant="outline" className="w-full border-white/10 hover:bg-white/5 text-gray-300">
                <ArrowLeft className="w-4 h-4 ml-2" />
                العودة للمتجر
              </Button>
            </Link>
            <Button
              variant="outline"
              onClick={() => logout()}
              className="w-full sm:w-auto border-red-500/30 text-red-400 hover:bg-red-500/10"
            >
              <LogOut className="w-4 h-4 ml-2" />
              تبديل الحساب
            </Button>
          </div>
        </div>
      </div>
    );
  }

  // Authenticated Admin verified
  return <>{children}</>;
}
