export interface NavItem {
  titleAr: string;
  titleEn: string;
  href: string;
  badge?: string;
  badgeColor?: 'luxury' | 'gold' | 'default' | 'success';
}

export const siteConfig = {
  name: 'VARELLION',
  fullName: 'VARELLION Accessories',
  taglineAr: 'شياكتك وهيبتك بأعلى جودة وأفضل سعر — ساعات، محافظ، وإكسسوارات رجالية مختارة بعناية',
  taglineEn: 'Curated Men’s Watches, Wallets & Accessories — Premium Style at Honest Value',
  descriptionAr:
    'متجر VARELLION وجهتك الأولى لأشيك الساعات، المحافظ، والإكسسوارات الرجالية المنتقاة بعناية في مصر. بنوفرلك خامات وتشطيب ممتاز، أسعار منافسة، مع حق المعاينة والفحص الكامل قبل الدفع عند الاستلام.',
  descriptionEn:
    'VARELLION is Egypt’s destination for curated men’s watches, premium wallets, and stylish accessories with full inspection before payment upon delivery.',
  phone: process.env.NEXT_PUBLIC_SUPPORT_PHONE || '+20 100 000 0000',
  whatsappUrl: process.env.NEXT_PUBLIC_WHATSAPP_URL || 'https://wa.me/201000000000',
  mainNav: [
    {
      titleAr: 'الرئيسية',
      titleEn: 'Home',
      href: '/',
    },
    {
      titleAr: 'الساعات الرجالية',
      titleEn: 'Watches',
      href: '/products?category=watches',
      badge: 'الأكثر طلباً',
      badgeColor: 'gold',
    },
    {
      titleAr: 'المحافظ والجلديات',
      titleEn: 'Leather Goods',
      href: '/products?category=leather-goods',
      badge: 'أعلى تقفيل',
      badgeColor: 'luxury',
    },
    {
      titleAr: 'الإكسسوارات الرجالية',
      titleEn: 'Accessories',
      href: '/products?category=accessories',
    },
    {
      titleAr: 'عروض حصرية',
      titleEn: 'Deals',
      href: '/products?featured=true',
      badge: 'تخفيضات',
      badgeColor: 'success',
    },
    {
      titleAr: 'تتبع طلبك',
      titleEn: 'Track Order',
      href: '/track-order',
    },
  ] as NavItem[],
  trustPillars: [
    {
      titleAr: 'معاينة وفحص قبل الدفع',
      descriptionAr: 'افتح الشحنة وافحص ساعتك ومشترياتك وتأكد من الجودة والخامة بنفسك قبل سداد أي مليم للمندوب.',
      icon: 'ShieldCheck',
    },
    {
      titleAr: 'صور حقيقية 100% على الطبيعة',
      descriptionAr: 'كل صورة معروضة على الموقع مطابقة تماماً للمنتج اللي هيوصلك في إيدك بدون تجميل أو تضليل.',
      icon: 'Sparkles',
    },
    {
      titleAr: 'أفضل قيمة مقابل سعر',
      descriptionAr: 'بنفرزلك أنضف كواليتي وتشطيب في السوق وبنوفرهالك بأفضل سعر تجاري منافس.',
      icon: 'Banknote',
    },
    {
      titleAr: 'تغطية 27 محافظة مصرية',
      descriptionAr: 'شحن سريع ومؤمن لباب منزلك في القاهرة، الدلتا والصعيد مع الدفع عند الاستلام.',
      icon: 'Truck',
    },
  ],
  governorates: [
    'القاهرة',
    'الجيزة',
    'الإسكندرية',
    'القليوبية',
    'الشرقية',
    'الدقهلية',
    'البحيرة',
    'كفر الشيخ',
    'الغربية',
    'المنوفية',
    'دمياط',
    'بورسعيد',
    'الإسماعيلية',
    'السويس',
    'شمال سيناء',
    'جنوب سيناء',
    'البحر الأحمر',
    'مطروح',
    'الوادي الجديد',
    'الفيوم',
    'بني سويف',
    'المنيا',
    'أسيوط',
    'سوهاج',
    'قنا',
    'الأقصر',
    'أسوان',
  ],
};
