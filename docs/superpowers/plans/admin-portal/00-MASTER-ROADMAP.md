# VARELLION — خطة تطوير لوحة الإدارة الاحترافية (Admin Portal Master Roadmap)

> **الهدف:** بناء لوحة تحكم وإدارة تجارية متكاملة وعالية الفخامة لمتجر **VARELLION**، متوافقة 100% مع معمارية Spring Boot 3.3.4 الحالية، ومقسمة لمراحل منفصلة (Milestones) تُسلَّم خطوة بخطوة للمراجعة والاعتماد.

---

## 🏛️ فلسفة التصميم والمعمارية (Architectural & Design Principles)

1. **هوية الفخامة (Luxury Design System):**
   - استخدام خطوط `Cinzel` للعناوين والأرقام، و `Tajawal` للنصوص العربية.
   - تناغم ألوان متجر VARELLION الفاخر: درجات الذهبي الملكي (`#876725` / `#D4AF37`)، الأسود الرخامي (`#0A0A0A` / `#121212`)، مع لمسات الزمرد الداكن.
   - تأثيرات الزجاج المصقول (`Glassmorphism`) والظلال الناعمة لبطاقات الإحصائيات وجداول البيانات.

2. **التوافق التام مع الـ Backend:**
   - التوافق التام مع جميع مسارات `/api/admin/**`.
   - استخدام نفس مسميات الكائنات و DTOs الموجودة في الـ Spring Boot (مثل `CreateProductRequest`، `OrderStatus`، `UpdateOrderStatusRequest`).
   - استهلاك التوكنات عديمة الحالة (`Bearer Token`) مع حفظ الكوكيز الآمنة `HttpOnly` لـ Refresh Token.

3. **حماية الصلاحيات الصارمة (Strict RBAC):**
   - منع أي مستخدم برتبة `USER` من رؤية أو طلب أي صفحة داخل مسار `/admin`.
   - إعادة التوجيه الفوري لصفحة تسجيل الدخول إذا لم يكن مسجلاً، أو صفحة `403 Forbidden` مخصصة وراقية إذا كان حسابه غير مصرح.

---

## 🗺️ خريطة المراحل المنفصلة (Milestones Breakdown)

تم تقسيم الخطة إلى **5 ملفات مستقلة**، بحيث يتم تنفيذ كل مرحلة واختبارها بالكامل، ثم عرضها عليك لطلب التعديلات أو الموافقة عليها قبل الانتقال للمرحلة التالية:

| المرحلة | اسم الملف | النطاق والمخرجات | التوافق مع Backend |
| :--- | :--- | :--- | :--- |
| **المرحلة 1** | [`01-ADMIN-SHELL-AND-SECURITY.md`](file:///home/mohamed-saad/Desktop/BRAND/docs/superpowers/plans/admin-portal/01-ADMIN-SHELL-AND-SECURITY.md) | **هيكل الإدارة العام والأمان:** الـ Layout الموحد، الشريط الجانبي الفاخر (Sidebar)، القائمة العلوية مع بيانات الأدمن، التبديل المتجاوب (Mobile Drawer)، وحاجز حماية الصلاحيات (`AdminAuthGuard`). | `ROLE_ADMIN` & `/api/auth/refresh` |
| **المرحلة 2** | [`02-CATALOG-PRODUCTS-AND-CATEGORIES.md`](file:///home/mohamed-saad/Desktop/BRAND/docs/superpowers/plans/admin-portal/02-CATALOG-PRODUCTS-AND-CATEGORIES.md) | **كتالوج المنتجات والأقسام:** جدول المنتجات، تفعيل/إيقاف البيع، نموذج إضافة/تعديل منتج بالصور والمخزون، وإدارة التصنيفات وتحديد ترتيبها. | `/api/admin/products/**` & `/api/admin/categories/**` |
| **المرحلة 3** | [`03-ORDER-FULFILLMENT-LIFECYCLE.md`](file:///home/mohamed-saad/Desktop/BRAND/docs/superpowers/plans/admin-portal/03-ORDER-FULFILLMENT-LIFECYCLE.md) | **إدارة وتنفيذ الطلبات:** صفحة الطلبات المحسنة، فلاتر الحالات، صفحة/درج تفاصيل الطلب الكاملة، سجل تغيير الحالة، تعديل ملاحظات الأدمن، وتعديل عنوان التوصيل. | `/api/admin/orders/**` |
| **المرحلة 4** | [`04-CUSTOMER-MANAGEMENT.md`](file:///home/mohamed-saad/Desktop/BRAND/docs/superpowers/plans/admin-portal/04-CUSTOMER-MANAGEMENT.md) | **إدارة العملاء والمستخدمين:** دليل العملاء المسجلين، ملخص المشتريات، صفحة تفاصيل العميل مع سجل كل طلباته، وإمكانية تجميد أو تنشيط الحساب. | `/api/admin/customers/**` |
| **المرحلة 5** | [`05-EXECUTIVE-ANALYTICS-DASHBOARD.md`](file:///home/mohamed-saad/Desktop/BRAND/docs/superpowers/plans/admin-portal/05-EXECUTIVE-ANALYTICS-DASHBOARD.md) | **لوحة المؤشرات والتحليلات المتقدمة:** رسوم بيانية تفاعلية للمبيعات حسب اليوم، تنبيهات نواقص المخزون الحرجة، مؤشرات الإيرادات (KPIs)، وروابط سريعة لأهم الإجراءات. | `/api/admin/dashboard/**` |

---

## 🔄 دورة العمل والموافقة (Workflow & Verification Gates)

```
[تنفيذ المرحلة المحددة] ➔ [فحص وتشغيل الاختبارات وتطابق الـ APIs] ➔ [عرض النتيجة الحية للمستخدم] ➔ [الموافقة أو التعديل] ➔ [الانتقال للمرحلة التالية]
```

> ⚠️ **تنبيه حازم:** لن يتم الانتقال من مرحلة لأخرى إلا بعد معاينتك الكاملة واعتمادك المباشر.
