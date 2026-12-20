import type { Metadata } from 'next';

export const metadata: Metadata = {
  title: 'تتبع شحنتك وطلبك | VARELLION',
  description:
    'تابع حالة طلبك وموعد توصيل شحنتك من متجر VARELLION في جميع محافظات مصر باستخدام رقم الطلب ورقم الهاتف.',
  alternates: {
    canonical: '/track-order',
  },
};

export default function TrackOrderLayout({ children }: { children: React.ReactNode }) {
  return children;
}
