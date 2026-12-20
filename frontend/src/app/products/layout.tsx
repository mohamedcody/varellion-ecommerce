import type { Metadata } from 'next';

export const metadata: Metadata = {
  title: 'الكتالوج الفاخر — ساعات ومحافظ وإكسسوارات رجالية | VARELLION',
  description:
    'تصفح كتالوج VARELLION الكامل من الساعات الرجالية، المحافظ الجلدية الطبيعية، والإكسسوارات في مصر مع المعاينة قبل الدفع والشحن لـ 27 محافظة.',
  alternates: {
    canonical: '/products',
  },
};

export default function ProductsLayout({ children }: { children: React.ReactNode }) {
  return children;
}
